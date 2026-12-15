package com.gasocuenca.app.domain.model

import java.text.Normalizer

data class SpanishProvince(
    val code: String,
    val name: String,
    val capitalName: String,
    val capitalLat: Double,
    val capitalLon: Double,
    val aliases: String = ""
) {
    val capitalLabel: String
        get() = if (capitalName.equals(name, ignoreCase = true)) {
            "$capitalName capital"
        } else {
            capitalName
        }

    fun matchesQuery(rawQuery: String): Boolean {
        val query = normalizeForSearch(rawQuery)
        if (query.isEmpty()) return true
        return normalizedSearchHaystack.contains(query)
    }

    private val normalizedSearchHaystack: String by lazy {
        normalizeForSearch("$code $name $capitalName $aliases")
    }

    companion object {
        val CUENCA = SpanishProvince(
            code = "16",
            name = "Cuenca",
            capitalName = "Cuenca",
            capitalLat = 40.0704,
            capitalLon = -2.1374,
            aliases = "Castilla-La Mancha"
        )

        val DEFAULT: SpanishProvince = CUENCA

        val ALL: List<SpanishProvince> = listOf(
            SpanishProvince("15", "A Coruña", "A Coruña", 43.3623, -8.4115, "La Coruña Coruna Galicia"),
            SpanishProvince("01", "Álava / Araba", "Vitoria-Gasteiz", 42.8467, -2.6716, "Alava Araba Vitoria Pais Vasco Euskadi"),
            SpanishProvince("02", "Albacete", "Albacete", 38.9943, -1.8585, "Castilla-La Mancha"),
            SpanishProvince("03", "Alicante / Alacant", "Alicante", 38.3452, -0.4810, "Comunidad Valenciana"),
            SpanishProvince("04", "Almería", "Almería", 36.8340, -2.4637, "Andalucia"),
            SpanishProvince("33", "Asturias", "Oviedo", 43.3619, -5.8494, "Gijon Principado de Asturias"),
            SpanishProvince("05", "Ávila", "Ávila", 40.6567, -4.6812, "Castilla y Leon"),
            SpanishProvince("06", "Badajoz", "Badajoz", 38.8794, -6.9707, "Merida Extremadura"),
            SpanishProvince("08", "Barcelona", "Barcelona", 41.3874, 2.1686, "Cataluna Catalunya"),
            SpanishProvince("48", "Bizkaia / Vizcaya", "Bilbao", 43.2630, -2.9350, "Bilbo Pais Vasco Euskadi"),
            SpanishProvince("09", "Burgos", "Burgos", 42.3440, -3.6969, "Castilla y Leon"),
            SpanishProvince("10", "Cáceres", "Cáceres", 39.4753, -6.3724, "Extremadura"),
            SpanishProvince("11", "Cádiz", "Cádiz", 36.5271, -6.2886, "Jerez Andalucia"),
            SpanishProvince("39", "Cantabria", "Santander", 43.4623, -3.8099, "Santander"),
            SpanishProvince("12", "Castellón / Castelló", "Castelló de la Plana", 39.9864, -0.0513, "Castellon de la Plana Comunidad Valenciana"),
            SpanishProvince("51", "Ceuta", "Ceuta", 35.8894, -5.3213, "Ciudad Autonoma"),
            SpanishProvince("13", "Ciudad Real", "Ciudad Real", 38.9848, -3.9274, "Castilla-La Mancha"),
            SpanishProvince("14", "Córdoba", "Córdoba", 37.8882, -4.7794, "Andalucia"),
            CUENCA,
            SpanishProvince("20", "Gipuzkoa / Guipúzcoa", "San Sebastián", 43.3183, -1.9812, "Donostia Pais Vasco Euskadi"),
            SpanishProvince("17", "Girona", "Girona", 41.9794, 2.8214, "Gerona Cataluna Catalunya"),
            SpanishProvince("18", "Granada", "Granada", 37.1773, -3.5986, "Andalucia"),
            SpanishProvince("19", "Guadalajara", "Guadalajara", 40.6325, -3.1602, "Castilla-La Mancha"),
            SpanishProvince("21", "Huelva", "Huelva", 37.2614, -6.9447, "Andalucia"),
            SpanishProvince("22", "Huesca", "Huesca", 42.1401, -0.4089, "Aragon"),
            SpanishProvince("07", "Illes Balears", "Palma", 39.5696, 2.6502, "Baleares Mallorca Menorca Ibiza Formentera"),
            SpanishProvince("23", "Jaén", "Jaén", 37.7796, -3.7849, "Andalucia"),
            SpanishProvince("26", "La Rioja", "Logroño", 42.4627, -2.4450, "Logrono Rioja"),
            SpanishProvince("35", "Las Palmas", "Las Palmas de G.C.", 28.1235, -15.4363, "Gran Canaria Lanzarote Fuerteventura Canarias"),
            SpanishProvince("24", "León", "León", 42.5987, -5.5671, "Castilla y Leon"),
            SpanishProvince("25", "Lleida", "Lleida", 41.6176, 0.6200, "Lerida Cataluna Catalunya"),
            SpanishProvince("27", "Lugo", "Lugo", 43.0097, -7.5568, "Galicia"),
            SpanishProvince("28", "Madrid", "Madrid", 40.4168, -3.7038, "Comunidad de Madrid"),
            SpanishProvince("29", "Málaga", "Málaga", 36.7213, -4.4214, "Marbella Andalucia"),
            SpanishProvince("52", "Melilla", "Melilla", 35.2923, -2.9381, "Ciudad Autonoma"),
            SpanishProvince("30", "Murcia", "Murcia", 37.9922, -1.1307, "Cartagena Region de Murcia"),
            SpanishProvince("31", "Navarra", "Pamplona", 42.8125, -1.6458, "Iruna Nafarroa"),
            SpanishProvince("32", "Ourense", "Ourense", 42.3358, -7.8639, "Orense Galicia"),
            SpanishProvince("34", "Palencia", "Palencia", 42.0096, -4.5288, "Castilla y Leon"),
            SpanishProvince("36", "Pontevedra", "Pontevedra", 42.4310, -8.6444, "Vigo Galicia"),
            SpanishProvince("37", "Salamanca", "Salamanca", 40.9701, -5.6635, "Castilla y Leon"),
            SpanishProvince("38", "Santa Cruz de Tenerife", "S.C. de Tenerife", 28.4636, -16.2518, "Tenerife La Palma La Gomera El Hierro Canarias"),
            SpanishProvince("40", "Segovia", "Segovia", 40.9429, -4.1088, "Castilla y Leon"),
            SpanishProvince("41", "Sevilla", "Sevilla", 37.3891, -5.9845, "Andalucia"),
            SpanishProvince("42", "Soria", "Soria", 41.7665, -2.4790, "Castilla y Leon"),
            SpanishProvince("43", "Tarragona", "Tarragona", 41.1189, 1.2445, "Reus Cataluna Catalunya"),
            SpanishProvince("44", "Teruel", "Teruel", 40.3456, -1.1065, "Aragon"),
            SpanishProvince("45", "Toledo", "Toledo", 39.8628, -4.0273, "Talavera Castilla-La Mancha"),
            SpanishProvince("46", "Valencia / València", "Valencia", 39.4699, -0.3763, "Comunidad Valenciana"),
            SpanishProvince("47", "Valladolid", "Valladolid", 41.6523, -4.7245, "Castilla y Leon"),
            SpanishProvince("49", "Zamora", "Zamora", 41.5035, -5.7468, "Castilla y Leon"),
            SpanishProvince("50", "Zaragoza", "Zaragoza", 41.6488, -0.8891, "Aragon")
        )

        private val byCode: Map<String, SpanishProvince> = ALL.associateBy { it.code }

        fun fromCode(code: String?): SpanishProvince {
            if (code.isNullOrBlank()) return DEFAULT
            val normalized = code.trim().padStart(2, '0')
            return byCode[normalized] ?: DEFAULT
        }

        fun normalizeForSearch(raw: String): String {
            val decomposed = Normalizer.normalize(raw.trim(), Normalizer.Form.NFD)
            return COMBINING_MARKS_REGEX.replace(decomposed, "").lowercase()
        }

        private val COMBINING_MARKS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")
    }
}
