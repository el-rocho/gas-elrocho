package com.gasocuenca.app

import com.gasocuenca.app.data.local.StationCacheManager
import com.gasocuenca.app.data.remote.AppUpdateChecker
import com.gasocuenca.app.data.remote.MitecoApiClient
import com.gasocuenca.app.data.remote.MitecoStationParser
import com.gasocuenca.app.domain.model.FuelType
import com.gasocuenca.app.domain.model.LocationSource
import com.gasocuenca.app.domain.model.RadiusFilter
import com.gasocuenca.app.domain.model.ReferenceLocation
import com.gasocuenca.app.domain.model.SpanishProvince
import com.gasocuenca.app.domain.util.GeoUtils
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DataParsingAndGeoTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun parseSpanishDecimal_handlesCommasSpacesAndInvalidValues() {
        assertEquals(1.549, MitecoStationParser.parseSpanishDecimal("1,549")!!, 0.0001)
        assertEquals(-2.1374, MitecoStationParser.parseSpanishDecimal(" -2,137400 ")!!, 0.0001)
        assertNull(MitecoStationParser.parseSpanishDecimal(""))
        assertNull(MitecoStationParser.parseSpanishDecimal("   "))
        assertNull(MitecoStationParser.parsePositivePrice("0,000"))
        assertNull(MitecoStationParser.parsePositivePrice("-1,200"))
    }

    @Test
    fun parseResponse_cleansStationsAndFiltersInvalidCoordinates() {
        val sampleJson = """
            {
              "Fecha": "14/12/2026 18:30:00",
              "ListaEESSPrecio": [
                {
                  "IDEESS": "1001",
                  "Rótulo": "PLENOIL CUENCA",
                  "Dirección": "AVENIDA DE LOS ALFARES, 12",
                  "Localidad": "CUENCA",
                  "Municipio": "Cuenca",
                  "C.P.": "16002",
                  "Horario": "L-D: 24H",
                  "Latitud": "40,068500",
                  "Longitud (WGS84)": "-2,141200",
                  "Tipo Venta": "P",
                  "Precio Gasolina 95 E5": "1,489",
                  "Precio Gasoleo A": "1,399",
                  "Precio Gasolina 98 E5": "",
                  "Precio Gasoleo Premium": "1,479"
                },
                {
                  "IDEESS": "1002",
                  "Rótulo": "COOPERATIVA SAN ISIDRO",
                  "Dirección": "CARRETERA S/N",
                  "Localidad": "MOTILLA DEL PALANCAR",
                  "Municipio": "Motilla del Palancar",
                  "C.P.": "16200",
                  "Horario": "L-S: 08:00-20:00",
                  "Latitud": "39,563000",
                  "Longitud (WGS84)": "-1,912000",
                  "Tipo Venta": "R",
                  "Precio Gasolina 95 E5": "1,410",
                  "Precio Gasoleo A": "1,320"
                },
                {
                  "IDEESS": "9999",
                  "Rótulo": "ESTACION CORRUPTA",
                  "Latitud": "0,000000",
                  "Longitud (WGS84)": "0,000000",
                  "Tipo Venta": "P",
                  "Precio Gasolina 95 E5": "1,500"
                }
              ],
              "ResultadoConsulta": "OK"
            }
        """.trimIndent()

        val (fecha, stations) = MitecoStationParser.parseResponse(sampleJson)

        assertEquals("14/12/2026 18:30:00", fecha)
        assertEquals(2, stations.size)

        val publicStation = stations.first { it.id == "1001" }
        assertFalse(publicStation.isRestricted)
        assertTrue(publicStation.is24Hours)
        assertEquals(1.489, publicStation.priceFor(FuelType.GASOLINA_95_E5)!!, 0.0001)
        assertNull(publicStation.priceFor(FuelType.GASOLINA_98_E5))

        val coopStation = stations.first { it.id == "1002" }
        assertTrue(coopStation.isRestricted)
        assertFalse(coopStation.is24Hours)
        assertEquals(1.320, coopStation.priceFor(FuelType.GASOLEO_A)!!, 0.0001)
    }

    @Test
    fun haversineAndRoadFactor_computesRealisticDistance() {
        // Cuenca capital -> Tarancón (~74 km línea recta)
        val straightKm = GeoUtils.haversineKm(40.0704, -2.1374, 40.0085, -3.0073)
        assertTrue("Expected ~74 km, got $straightKm", straightKm in 70.0..78.0)

        val roadKm = GeoUtils.estimatedRoadKm(straightKm)
        assertEquals(straightKm * 1.25, roadKm, 0.001)
    }

    @Test
    fun stationCacheManager_respects30MinuteTtl() = runTest {
        val cache = StationCacheManager(tempFolder.root)
        val t0 = 1_700_000_000_000L
        cache.save(rawJson = """{"Fecha":"ok","ListaEESSPrecio":[]}""", fetchedAtEpochMs = t0)

        // A los 29 minutos sigue siendo válida
        val valid = cache.readIfValid(nowEpochMs = t0 + 29L * 60L * 1000L)
        assertNotNull(valid)

        // A los 31 minutos caduca, pero readAny() sigue devolviéndola como respaldo offline
        val expired = cache.readIfValid(nowEpochMs = t0 + 31L * 60L * 1000L)
        assertNull(expired)
        assertNotNull(cache.readAny())
    }

    @Test
    fun radiusFilters_matchProvincePresets() {
        val labels = RadiusFilter.entries.map { it.label }
        val kms = RadiusFilter.entries.map { it.radiusKm }

        assertEquals(listOf("5 km", "10 km", "15 km", "Provincia"), labels)
        assertEquals(listOf(5.0, 10.0, 15.0, null), kms)
    }

    @Test
    fun spanishProvinces_coverAll52OfficialCodesAndSupportSearch() {
        assertEquals(52, SpanishProvince.ALL.size)

        val expectedCodes = (1..52).map { it.toString().padStart(2, '0') }.toSet()
        val actualCodes = SpanishProvince.ALL.map { it.code }.toSet()
        assertEquals(expectedCodes, actualCodes)

        SpanishProvince.ALL.forEach { province ->
            assertTrue("Invalid lat for ${province.name}", province.capitalLat in 27.0..45.0)
            assertTrue("Invalid lon for ${province.name}", province.capitalLon in -19.0..5.0)
        }

        assertEquals(SpanishProvince.CUENCA, SpanishProvince.fromCode("16"))
        assertEquals(SpanishProvince.CUENCA, SpanishProvince.fromCode(null))
        assertEquals(SpanishProvince.CUENCA, SpanishProvince.fromCode("99"))
        assertEquals("Madrid", SpanishProvince.fromCode("28").name)
        assertEquals("01", SpanishProvince.fromCode("1").code)

        assertTrue(SpanishProvince.fromCode("01").matchesQuery("alava"))
        assertTrue(SpanishProvince.fromCode("01").matchesQuery("vitoria"))
        assertTrue(SpanishProvince.fromCode("48").matchesQuery("bilbao"))
        assertTrue(SpanishProvince.fromCode("07").matchesQuery("mallorca"))
        assertTrue(SpanishProvince.fromCode("26").matchesQuery("logrono"))
        assertTrue(SpanishProvince.fromCode("38").matchesQuery("tenerife"))
        assertTrue(SpanishProvince.fromCode("15").matchesQuery("coruna"))
        assertFalse(SpanishProvince.fromCode("16").matchesQuery("madrid"))

        val madridRef = ReferenceLocation.forProvinceCapital(SpanishProvince.fromCode("28"))
        assertEquals(LocationSource.PROVINCE_CAPITAL, madridRef.source)
        assertEquals("Madrid capital", madridRef.label)
        assertEquals(40.4168, madridRef.latitude, 0.001)
    }

    @Test
    fun provinceEndpointsAndIsolatedCaches_workPerProvince() = runTest {
        val madridEndpoints = MitecoApiClient.endpointsForProvince("28")
        assertEquals(2, madridEndpoints.size)
        assertTrue(madridEndpoints[0].endsWith("/FiltroProvincia/28"))
        assertTrue(madridEndpoints[1].endsWith("/FiltroProvincia/28"))

        val alavaEndpoints = MitecoApiClient.endpointsForProvince("1")
        assertTrue(alavaEndpoints[0].endsWith("/FiltroProvincia/01"))

        val cache = StationCacheManager(tempFolder.root)
        val t0 = 1_700_000_000_000L
        val cuencaKey = StationCacheManager.cacheKeyForProvince("16")
        val madridKey = StationCacheManager.cacheKeyForProvince("28")

        cache.save("""{"Fecha":"cuenca","ListaEESSPrecio":[]}""", cacheKey = cuencaKey, fetchedAtEpochMs = t0)
        cache.save("""{"Fecha":"madrid","ListaEESSPrecio":[]}""", cacheKey = madridKey, fetchedAtEpochMs = t0)

        assertTrue(cache.readIfValid(cacheKey = cuencaKey, nowEpochMs = t0 + 1_000L)!!.rawJson.contains("cuenca"))
        assertTrue(cache.readIfValid(cacheKey = madridKey, nowEpochMs = t0 + 1_000L)!!.rawJson.contains("madrid"))
    }

    @Test
    fun customApiValidationAndHeaderParsing_workAsExpected() {
        assertTrue(MitecoApiClient.isValidEndpointUrl(MitecoApiClient.PRIMARY_CUENCA_ENDPOINT))
        assertTrue(MitecoApiClient.isValidEndpointUrl("http://192.168.1.10:8080/api/stations"))
        assertFalse(MitecoApiClient.isValidEndpointUrl("ftp://example.com/data.json"))
        assertFalse(MitecoApiClient.isValidEndpointUrl("not-a-url"))

        assertNull(MitecoApiClient.parseOptionalHeader("   "))
        assertEquals(
            "X-API-Key" to "secret123",
            MitecoApiClient.parseOptionalHeader("X-API-Key: secret123")
        )
        assertEquals(
            "Authorization" to "Bearer my-token",
            MitecoApiClient.parseOptionalHeader("my-token")
        )
    }

    @Test
    fun parseResponse_supportsGenericAlternativeApiJson() {
        val genericJson = """
            {
              "updatedAt": "2026-12-15 11:00",
              "stations": [
                {
                  "id": "alt-1",
                  "name": "LOW COST CUENCA",
                  "address": "Polígono SEPES",
                  "city": "Cuenca",
                  "lat": 40.0612,
                  "lng": -2.1489,
                  "hours": "24H",
                  "prices": {
                    "gasolina95": 1.449,
                    "diesel": "1,359"
                  }
                }
              ]
            }
        """.trimIndent()

        val (date, stations) = MitecoStationParser.parseResponse(genericJson)

        assertEquals("2026-12-15 11:00", date)
        assertEquals(1, stations.size)
        val station = stations.first()
        assertEquals("alt-1", station.id)
        assertEquals("LOW COST CUENCA", station.brand)
        assertTrue(station.is24Hours)
        assertEquals(1.449, station.priceFor(FuelType.GASOLINA_95_E5)!!, 0.0001)
        assertEquals(1.359, station.priceFor(FuelType.GASOLEO_A)!!, 0.0001)
    }

    @Test
    fun appUpdateChecker_comparesSemverAndParsesGitHubReleaseJson() {
        assertTrue(AppUpdateChecker.isNewerVersion("v1.1.6", "1.1.5"))
        assertTrue(AppUpdateChecker.isNewerVersion("v1.2.0", "1.1.9"))
        assertTrue(AppUpdateChecker.isNewerVersion("v1.10.0", "1.2.0"))
        assertTrue(AppUpdateChecker.isNewerVersion("2.0.0", "1.9.9"))
        assertFalse(AppUpdateChecker.isNewerVersion("v1.1.5", "1.1.5"))
        assertFalse(AppUpdateChecker.isNewerVersion("v1.1.4", "1.1.5"))
        assertFalse(AppUpdateChecker.isNewerVersion("invalid", "1.1.5"))

        val releaseJson = """
            {
              "tag_name": "v1.2.0",
              "html_url": "https://github.com/el-rocho/gas-elrocho/releases/tag/v1.2.0",
              "draft": false,
              "prerelease": false
            }
        """.trimIndent()
        val parsed = AppUpdateChecker.parseLatestReleaseJson(releaseJson)
        assertNotNull(parsed)
        assertEquals("v1.2.0", parsed!!.latestVersion)
        assertEquals("https://github.com/el-rocho/gas-elrocho/releases/tag/v1.2.0", parsed.releaseUrl)

        val prereleaseJson = """{"tag_name":"v2.0.0-beta1","prerelease":true}"""
        assertNull(AppUpdateChecker.parseLatestReleaseJson(prereleaseJson))
    }
}
