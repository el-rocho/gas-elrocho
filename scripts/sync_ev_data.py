#!/usr/bin/env python3
"""
Descarga el feed oficial DATEX II v3 de electrolineras del NAP DGT / MITERD
y genera 52 ficheros JSON compactos por provincia (01.json..52.json) + meta.json,
totalmente compatibles con el modelo @Serializable EvStation de gas-elrocho.

Solo usa la biblioteca estándar de Python 3 (sin dependencias externas).
"""

from __future__ import annotations

import argparse
import gzip
import io
import json
import os
import sys
import unicodedata
import urllib.request
import xml.etree.ElementTree as ET
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

NAP_ELECTROLINERAS_URL = (
    "https://nap.dgt.es/datex2/v3/miterd/"
    "EnergyInfrastructureTablePublication/electrolineras.xml"
)
MIN_EXPECTED_STATIONS = 1000

SPANISH_PROVINCES: list[tuple[str, str]] = [
    ("01", "Álava / Araba"),
    ("02", "Albacete"),
    ("03", "Alicante / Alacant"),
    ("04", "Almería"),
    ("05", "Ávila"),
    ("06", "Badajoz"),
    ("07", "Illes Balears"),
    ("08", "Barcelona"),
    ("09", "Burgos"),
    ("10", "Cáceres"),
    ("11", "Cádiz"),
    ("12", "Castellón / Castelló"),
    ("13", "Ciudad Real"),
    ("14", "Córdoba"),
    ("15", "A Coruña"),
    ("16", "Cuenca"),
    ("17", "Girona"),
    ("18", "Granada"),
    ("19", "Guadalajara"),
    ("20", "Gipuzkoa / Guipúzcoa"),
    ("21", "Huelva"),
    ("22", "Huesca"),
    ("23", "Jaén"),
    ("24", "León"),
    ("25", "Lleida"),
    ("26", "La Rioja"),
    ("27", "Lugo"),
    ("28", "Madrid"),
    ("29", "Málaga"),
    ("30", "Murcia"),
    ("31", "Navarra"),
    ("32", "Ourense"),
    ("33", "Asturias"),
    ("34", "Palencia"),
    ("35", "Las Palmas"),
    ("36", "Pontevedra"),
    ("37", "Salamanca"),
    ("38", "Santa Cruz de Tenerife"),
    ("39", "Cantabria"),
    ("40", "Segovia"),
    ("41", "Sevilla"),
    ("42", "Soria"),
    ("43", "Tarragona"),
    ("44", "Teruel"),
    ("45", "Toledo"),
    ("46", "Valencia / València"),
    ("47", "Valladolid"),
    ("48", "Bizkaia / Vizcaya"),
    ("49", "Zamora"),
    ("50", "Zaragoza"),
    ("51", "Ceuta"),
    ("52", "Melilla"),
]


def strip_ns(tag: str) -> str:
    idx = tag.rfind("}")
    return tag[idx + 1 :] if idx >= 0 else tag


def normalize_spaces(value: str) -> str:
    return " ".join(value.split())


def normalize_search(value: str) -> str:
    decomposed = unicodedata.normalize("NFD", value.strip())
    without_marks = "".join(ch for ch in decomposed if unicodedata.category(ch) != "Mn")
    return without_marks.lower()


NORMALIZED_PROVINCES: list[tuple[str, str, list[str]]] = [
    (
        code,
        normalize_search(name),
        [p.strip() for p in normalize_search(name).split("/") if p.strip()],
    )
    for code, name in SPANISH_PROVINCES
]


def format_iso_date_compact(raw_iso: str) -> str:
    trimmed = raw_iso.strip()
    if len(trimmed) < 10 or trimmed[4] != "-" or trimmed[7] != "-":
        return trimmed
    year, month, day = trimmed[0:4], trimmed[5:7], trimmed[8:10]
    date_str = f"{day}/{month}/{year}"
    if len(trimmed) >= 16 and trimmed[10] == "T":
        return f"{date_str} {trimmed[11:16]}"
    return date_str


def resolve_province_code(postcode: str, province_name: str) -> str | None:
    digits = "".join(ch for ch in postcode if ch.isdigit())
    if len(digits) in (4, 5):
        padded = digits.zfill(5)
        prefix = padded[:2]
        if 1 <= int(prefix) <= 52:
            return prefix

    if not province_name.strip():
        return None

    trimmed = province_name.strip()
    candidates = [trimmed]
    if "/" in trimmed:
        candidates.extend(p.strip() for p in trimmed.split("/") if p.strip())
    if "," in trimmed:
        parts = [p.strip() for p in trimmed.split(",") if p.strip()]
        if len(parts) == 2:
            candidates.append(f"{parts[1]} {parts[0]}")

    norm_candidates = list(dict.fromkeys(normalize_search(c) for c in candidates))

    for cand in norm_candidates:
        for code, full_norm, tokens in NORMALIZED_PROVINCES:
            if full_norm == cand or cand in tokens:
                return code

    for cand in norm_candidates:
        for code, full_norm, _ in NORMALIZED_PROVINCES:
            if cand in full_norm or full_norm in cand:
                return code

    return None


def map_connector_type(raw: str) -> tuple[str, bool]:
    norm = raw.strip().lower()
    if "t2combo" in norm or "ccs" in norm:
        return "CCS2", True
    if "t2" in norm:
        return "TYPE_2", False
    if "chademo" in norm:
        return "CHADEMO", True
    if norm.startswith("domestic"):
        return "SCHUKO", False
    if "t1" in norm:
        return "TYPE_1", False
    if "60309" in norm:
        return "CEE", False
    return "OTHER", False


def map_auth_method(raw: str) -> str | None:
    mapping = {
        "apps": "APPS",
        "app": "APPS",
        "rfid": "RFID",
        "creditcard": "CREDIT_CARD",
        "debitcard": "DEBIT_CARD",
        "nfc": "NFC",
        "pinpad": "PINPAD",
    }
    return mapping.get(raw.strip().lower())


def detect_24_hours(hours_id: str, label: str) -> bool:
    upper_id = hours_id.upper()
    if "24/7" in upper_id or "24H" in upper_id:
        return True
    if not label:
        return False
    upper_label = label.upper()
    if "24H" in upper_label or "24/7" in upper_label or "24 HORAS" in upper_label:
        return True
    count = 0
    idx = upper_label.find("00:00")
    while idx >= 0:
        window_end = min(len(upper_label), idx + 22)
        chunk = upper_label[idx + 5 : window_end]
        if "-" in chunk and ("23:59" in chunk or "24:00" in chunk):
            count += 1
            if count >= 7:
                return True
        idx = upper_label.find("00:00", idx + 5)
    return False


def parse_float(raw: str | None) -> float | None:
    if not raw:
        return None
    try:
        return float(raw.strip().replace(",", "."))
    except ValueError:
        return None


def parse_site(site_elem: ET.Element) -> tuple[str, dict[str, Any]] | None:
    site_id = (site_elem.attrib.get("id") or "").strip()
    site_name = ""
    operator_name = ""
    address = ""
    municipality = ""
    province_text = ""
    postcode = ""
    schedule_label = ""
    operating_hours_id = ""
    last_updated = ""
    lat: float | None = None
    lon: float | None = None
    auth_methods: list[str] = []
    auth_seen: set[str] = set()
    evse_ids: list[str] = []
    evse_seen: set[str] = set()
    raw_connectors: list[dict[str, Any]] = []

    for child in site_elem:
        cname = strip_ns(child.tag)
        if cname == "name" and not site_name:
            for val in child.iter():
                if strip_ns(val.tag) == "value" and val.text and val.text.strip():
                    site_name = normalize_spaces(val.text)
                    break
        elif cname == "lastUpdated" and child.text:
            last_updated = child.text.strip()
        elif cname == "operatingHours":
            operating_hours_id = (child.attrib.get("id") or "").strip()
            for sub in child:
                if strip_ns(sub.tag) == "label" and sub.text and sub.text.strip():
                    schedule_label = normalize_spaces(sub.text)
        elif cname == "operator":
            for sub in child.iter():
                if strip_ns(sub.tag) == "value" and sub.text and sub.text.strip():
                    operator_name = normalize_spaces(sub.text)
                    break
        elif cname == "locationReference":
            for sub in child.iter():
                sname = strip_ns(sub.tag)
                if sname == "postcode" and sub.text and sub.text.strip():
                    postcode = sub.text.strip()
                elif sname == "latitude" and sub.text:
                    lat = parse_float(sub.text)
                elif sname == "longitude" and sub.text:
                    lon = parse_float(sub.text)
                elif sname == "value" and sub.text and sub.text.strip():
                    line = sub.text.strip()
                    lower = line.lower()
                    if lower.startswith("dirección:") or lower.startswith("direccion:"):
                        address = normalize_spaces(line.split(":", 1)[1])
                    elif lower.startswith("municipio:"):
                        municipality = normalize_spaces(line.split(":", 1)[1])
                    elif lower.startswith("provincia:"):
                        province_text = normalize_spaces(line.split(":", 1)[1])
        elif cname == "energyInfrastructureStation":
            for st_child in child:
                st_name = strip_ns(st_child.tag)
                if st_name == "authenticationAndIdentificationMethods" and st_child.text:
                    mapped = map_auth_method(st_child.text)
                    if mapped and mapped not in auth_seen:
                        auth_seen.add(mapped)
                        auth_methods.append(mapped)
                elif st_name == "refillPoint":
                    for rp_child in st_child:
                        rp_name = strip_ns(rp_child.tag)
                        if rp_name == "name":
                            for val in rp_child.iter():
                                if strip_ns(val.tag) == "value" and val.text:
                                    evse_txt = val.text.strip()
                                    if "*" in evse_txt and evse_txt not in evse_seen and len(evse_ids) < 12:
                                        evse_seen.add(evse_txt)
                                        evse_ids.append(evse_txt)
                        elif rp_name == "connector":
                            c_type_raw = ""
                            c_mode_raw = ""
                            c_watts = 0.0
                            c_voltage: int | None = None
                            c_current: int | None = None
                            for c_sub in rp_child:
                                c_sub_name = strip_ns(c_sub.tag)
                                if not c_sub.text:
                                    continue
                                if c_sub_name == "connectorType":
                                    c_type_raw = c_sub.text.strip()
                                elif c_sub_name == "chargingMode":
                                    c_mode_raw = c_sub.text.strip()
                                elif c_sub_name == "maxPowerAtSocket":
                                    c_watts = parse_float(c_sub.text) or 0.0
                                elif c_sub_name == "voltage":
                                    v = parse_float(c_sub.text)
                                    if v and v > 0:
                                        c_voltage = round(v)
                                elif c_sub_name == "maximumCurrent":
                                    a = parse_float(c_sub.text)
                                    if a and a > 0:
                                        c_current = round(a)
                            c_type, is_dc_typical = map_connector_type(c_type_raw)
                            power_kw = max(0.0, round((c_watts / 1000.0) * 10.0) / 10.0)
                            is_dc = (
                                "dc" in c_mode_raw.lower()
                                or "mode4" in c_mode_raw.lower()
                                or is_dc_typical
                            )
                            raw_connectors.append(
                                {
                                    "type": c_type,
                                    "powerKw": power_kw,
                                    "isDc": is_dc,
                                    "voltage": c_voltage,
                                    "maxCurrent": c_current,
                                }
                            )

    if lat is None or lon is None:
        return None
    if (lat == 0.0 and lon == 0.0) or not (27.0 <= lat <= 45.0) or not (-19.0 <= lon <= 5.0):
        return None
    if not raw_connectors:
        return None

    province_code = resolve_province_code(postcode, province_text)
    if not province_code:
        return None

    # Agrupar conectores equivalentes
    grouped: dict[tuple[str, float, bool], dict[str, Any]] = {}
    for conn in raw_connectors:
        key = (conn["type"], conn["powerKw"], conn["isDc"])
        existing = grouped.get(key)
        if existing is None:
            entry: dict[str, Any] = {
                "type": conn["type"],
                "powerKw": conn["powerKw"],
                "isDc": conn["isDc"],
                "count": 1,
            }
            if conn["voltage"] is not None:
                entry["voltage"] = conn["voltage"]
            if conn["maxCurrent"] is not None:
                entry["maxCurrent"] = conn["maxCurrent"]
            grouped[key] = entry
        else:
            existing["count"] += 1
            if "voltage" not in existing and conn["voltage"] is not None:
                existing["voltage"] = conn["voltage"]
            if "maxCurrent" not in existing and conn["maxCurrent"] is not None:
                existing["maxCurrent"] = conn["maxCurrent"]

    connectors_list = sorted(
        grouped.values(),
        key=lambda g: (-g["powerKw"], -g["count"]),
    )

    is_24h = detect_24_hours(operating_hours_id, schedule_label)
    if is_24h:
        clean_schedule = "24 horas (L-D)"
    elif schedule_label:
        clean_schedule = schedule_label
    elif operating_hours_id and operating_hours_id.lower() != "horario habitual":
        clean_schedule = operating_hours_id
    else:
        clean_schedule = ""

    digits_pc = "".join(ch for ch in postcode if ch.isdigit())
    clean_postcode = digits_pc.zfill(5) if len(digits_pc) in (4, 5) else postcode.strip()

    station_obj: dict[str, Any] = {
        "id": site_id or f"{lat}_{lon}_{site_name}",
        "name": site_name,
        "operatorName": operator_name,
        "address": address,
        "municipality": municipality,
        "provinceCode": province_code,
        "postalCode": clean_postcode,
        "schedule": clean_schedule,
        "is24Hours": is_24h,
        "latitude": lat,
        "longitude": lon,
        "connectors": connectors_list,
    }
    if evse_ids:
        station_obj["evseIds"] = evse_ids
    if auth_methods:
        station_obj["authMethods"] = auth_methods
    if last_updated:
        station_obj["lastUpdated"] = format_iso_date_compact(last_updated)

    return province_code, station_obj


def open_source_stream(input_file: str | None, url: str) -> io.BufferedIOBase:
    if input_file:
        path = Path(input_file)
        if path.suffix == ".gz":
            return gzip.open(path, "rb")
        return open(path, "rb")

    req = urllib.request.Request(
        url,
        headers={
            "Accept": "application/xml, text/xml",
            "Accept-Encoding": "gzip",
            "User-Agent": "gas-elrocho-sync/1.2 (+https://github.com/el-rocho/gas-elrocho)",
        },
    )
    resp = urllib.request.urlopen(req, timeout=60)
    if resp.headers.get("Content-Encoding", "").lower() == "gzip":
        return gzip.GzipFile(fileobj=resp)
    return resp


def main() -> int:
    parser = argparse.ArgumentParser(description="Sincroniza y particiona electrolineras NAP DGT por provincia.")
    parser.add_argument("--output-dir", required=True, help="Directorio destino para meta.json y provinces/*.json")
    parser.add_argument("--input-file", default=None, help="Archivo XML o .xml.gz local (opcional, para pruebas)")
    parser.add_argument("--url", default=NAP_ELECTROLINERAS_URL, help="URL oficial del feed DATEX II v3")
    args = parser.parse_args()

    out_dir = Path(args.output_dir)
    provinces_dir = out_dir / "provinces"
    provinces_dir.mkdir(parents=True, exist_ok=True)

    by_province: dict[str, list[dict[str, Any]]] = {code: [] for code, _ in SPANISH_PROVINCES}
    publication_time_raw = ""

    with open_source_stream(args.input_file, args.url) as stream:
        for _, elem in ET.iterparse(stream, events=("end",)):
            local = strip_ns(elem.tag)
            if local == "publicationTime" and not publication_time_raw and elem.text:
                publication_time_raw = elem.text.strip()
            elif local == "energyInfrastructureSite":
                parsed = parse_site(elem)
                if parsed is not None:
                    prov_code, station = parsed
                    if prov_code in by_province:
                        by_province[prov_code].append(station)
                elem.clear()

    total_stations = sum(len(v) for v in by_province.values())
    if total_stations < MIN_EXPECTED_STATIONS:
        print(
            f"ERROR: Solo se parsearon {total_stations} electrolineras (mínimo esperado: {MIN_EXPECTED_STATIONS}). Abortando.",
            file=sys.stderr,
        )
        return 1

    publication_date = format_iso_date_compact(publication_time_raw)
    generated_at_utc = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")

    province_counts: dict[str, int] = {}
    for code, _ in SPANISH_PROVINCES:
        stations = by_province[code]
        province_counts[code] = len(stations)
        payload = {
            "publicationDate": publication_date,
            "generatedAtUtc": generated_at_utc,
            "provinceCode": code,
            "stations": stations,
        }
        (provinces_dir / f"{code}.json").write_text(
            json.dumps(payload, ensure_ascii=False, separators=(",", ":")),
            encoding="utf-8",
        )

    meta = {
        "source": "NAP DGT / MITERD (DATEX II v3)",
        "sourceUrl": args.url,
        "publicationDate": publication_date,
        "generatedAtUtc": generated_at_utc,
        "totalStations": total_stations,
        "provinceCounts": province_counts,
    }
    (out_dir / "meta.json").write_text(
        json.dumps(meta, ensure_ascii=False, indent=2),
        encoding="utf-8",
    )

    readme = (
        "# gas-elrocho — Datos de electrolineras por provincia (NAP DGT)\n\n"
        "Esta rama se actualiza automáticamente cada día mediante GitHub Actions a partir "
        "del feed oficial abierto del Punto de Acceso Nacional de la DGT / MITERD (DATEX II v3).\n\n"
        f"- **Última publicación oficial NAP DGT:** `{publication_date}`\n"
        f"- **Generado (UTC):** `{generated_at_utc}`\n"
        f"- **Total estaciones en España:** `{total_stations}`\n"
    )
    (out_dir / "README.md").write_text(readme, encoding="utf-8")

    print(
        f"OK: {total_stations} electrolineras particionadas en 52 provincias "
        f"(NAP DGT: {publication_date}, generado: {generated_at_utc})."
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
