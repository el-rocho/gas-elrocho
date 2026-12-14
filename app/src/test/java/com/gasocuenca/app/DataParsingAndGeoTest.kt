package com.gasocuenca.app

import com.gasocuenca.app.data.local.StationCacheManager
import com.gasocuenca.app.data.remote.MitecoStationParser
import com.gasocuenca.app.domain.model.FuelType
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
}
