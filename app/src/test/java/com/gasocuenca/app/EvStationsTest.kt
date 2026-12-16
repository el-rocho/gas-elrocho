package com.gasocuenca.app

import com.gasocuenca.app.data.local.EvStationCacheManager
import com.gasocuenca.app.data.remote.NapDatexXmlParser
import com.gasocuenca.app.data.remote.NapDgtApiClient
import com.gasocuenca.app.domain.model.EnergyMode
import com.gasocuenca.app.domain.model.EvAuthMethod
import com.gasocuenca.app.domain.model.EvConnectorFilter
import com.gasocuenca.app.domain.model.EvConnectorGroup
import com.gasocuenca.app.domain.model.EvConnectorType
import com.gasocuenca.app.domain.model.EvPowerFilter
import com.gasocuenca.app.domain.model.EvPowerTier
import com.gasocuenca.app.domain.model.EvRankingSortOrder
import com.gasocuenca.app.domain.model.EvStation
import com.gasocuenca.app.domain.model.RadiusFilter
import com.gasocuenca.app.domain.model.ReferenceLocation
import com.gasocuenca.app.domain.model.ReveEvseAvailability
import com.gasocuenca.app.domain.util.EvMetricsUtils
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.StringReader

class EvStationsTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun napDatexXmlParser_parsesRealSampleGroupsConnectorsAndExtractsEvseIds() {
        val sampleXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <d2:payload xmlns:d2="http://datex2.eu/schema/3/d2Payload"
                        xmlns:com="http://datex2.eu/schema/3/common"
                        xmlns:loc="http://datex2.eu/schema/3/locationReferencing"
                        xmlns:egi="http://datex2.eu/schema/3/energyInfrastructure"
                        xmlns:fac="http://datex2.eu/schema/3/facilities"
                        xmlns:locx="http://datex2.eu/schema/3/locationExtension"
                        xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance">
                <com:publicationTime>2026-12-16T10:16:42.209+01:00</com:publicationTime>
                <egi:energyInfrastructureTable id="ELECTROLINERAS" version="20261216">
                    <egi:energyInfrastructureSite id="2023002326" version="">
                        <fac:name><com:values><com:value lang="es">Hub Cuenca Mirador</com:value></com:values></fac:name>
                        <fac:lastUpdated>2026-11-10T09:30:00.000+01:00</fac:lastUpdated>
                        <fac:operatingHours xsi:type="fac:OperatingHoursSpecification" id="24/7" version="">
                            <fac:label/>
                        </fac:operatingHours>
                        <fac:locationReference xsi:type="loc:PointLocation">
                            <loc:_locationReferenceExtension>
                                <loc:facilityLocation>
                                    <locx:address>
                                        <locx:postcode>16004</locx:postcode>
                                        <locx:addressLine order="1"><locx:text><com:values><com:value lang="es">Dirección: Avda. del Mediterráneo 10</com:value></com:values></locx:text></locx:addressLine>
                                        <locx:addressLine order="2"><locx:text><com:values><com:value lang="es">Municipio: Cuenca</com:value></com:values></locx:text></locx:addressLine>
                                        <locx:addressLine order="3"><locx:text><com:values><com:value lang="es">Provincia: Cuenca</com:value></com:values></locx:text></locx:addressLine>
                                    </locx:address>
                                </loc:facilityLocation>
                            </loc:_locationReferenceExtension>
                            <loc:coordinatesForDisplay>
                                <loc:latitude>40.0681</loc:latitude>
                                <loc:longitude>-2.1392</loc:longitude>
                            </loc:coordinatesForDisplay>
                        </fac:locationReference>
                        <fac:operator xsi:type="fac:OrganisationSpecification" id="ES*ZUN" version="">
                            <fac:name><com:values><com:value lang="es">Zunder</com:value></com:values></fac:name>
                        </fac:operator>
                        <egi:energyInfrastructureStation id="2023002326_1" version="">
                            <egi:authenticationAndIdentificationMethods>apps</egi:authenticationAndIdentificationMethods>
                            <egi:authenticationAndIdentificationMethods>creditCard</egi:authenticationAndIdentificationMethods>
                            <egi:refillPoint id="RP1" version="">
                                <fac:name><com:values><com:value lang="es">ES*ZUN*E0001</com:value></com:values></fac:name>
                                <egi:connector>
                                    <egi:connectorType>iec62196T2COMBO</egi:connectorType>
                                    <egi:chargingMode>mode4DC</egi:chargingMode>
                                    <egi:maxPowerAtSocket>180000.0</egi:maxPowerAtSocket>
                                    <egi:voltage>920.0</egi:voltage>
                                    <egi:maximumCurrent>300.0</egi:maximumCurrent>
                                </egi:connector>
                            </egi:refillPoint>
                            <egi:refillPoint id="RP2" version="">
                                <fac:name><com:values><com:value lang="es">ES*ZUN*E0002</com:value></com:values></fac:name>
                                <egi:connector>
                                    <egi:connectorType>iec62196T2COMBO</egi:connectorType>
                                    <egi:chargingMode>mode4DC</egi:chargingMode>
                                    <egi:maxPowerAtSocket>180000.0</egi:maxPowerAtSocket>
                                    <egi:voltage>920.0</egi:voltage>
                                    <egi:maximumCurrent>300.0</egi:maximumCurrent>
                                </egi:connector>
                                <egi:connector>
                                    <egi:connectorType>iec62196T2</egi:connectorType>
                                    <egi:chargingMode>mode3AC3P</egi:chargingMode>
                                    <egi:maxPowerAtSocket>22000.0</egi:maxPowerAtSocket>
                                </egi:connector>
                            </egi:refillPoint>
                        </egi:energyInfrastructureStation>
                    </egi:energyInfrastructureSite>
                    <egi:energyInfrastructureSite id="2023002088" version="">
                        <fac:name><com:values><com:value lang="es">Palma Centro</com:value></com:values></fac:name>
                        <fac:locationReference xsi:type="loc:PointLocation">
                            <loc:_locationReferenceExtension>
                                <loc:facilityLocation>
                                    <locx:address>
                                        <locx:postcode>7011</locx:postcode>
                                        <locx:addressLine order="2"><locx:text><com:values><com:value lang="es">Municipio: Palma</com:value></com:values></locx:text></locx:addressLine>
                                        <locx:addressLine order="3"><locx:text><com:values><com:value lang="es">Provincia: Balears, Illes</com:value></com:values></locx:text></locx:addressLine>
                                    </locx:address>
                                </loc:facilityLocation>
                            </loc:_locationReferenceExtension>
                            <loc:coordinatesForDisplay>
                                <loc:latitude>39.5948</loc:latitude>
                                <loc:longitude>2.63586</loc:longitude>
                            </loc:coordinatesForDisplay>
                        </fac:locationReference>
                        <egi:energyInfrastructureStation id="2023002088_1" version="">
                            <egi:refillPoint id="RP3" version="">
                                <egi:connector>
                                    <egi:connectorType>iec62196T2</egi:connectorType>
                                    <egi:chargingMode>mode3AC3P</egi:chargingMode>
                                    <egi:maxPowerAtSocket>22000.0</egi:maxPowerAtSocket>
                                </egi:connector>
                            </egi:refillPoint>
                        </egi:energyInfrastructureStation>
                    </egi:energyInfrastructureSite>
                </egi:energyInfrastructureTable>
            </d2:payload>
        """.trimIndent()

        val result = NapDatexXmlParser.parseStream(sampleXml.byteInputStream())

        assertEquals("16/12/2026 10:16", result.publicationDate)
        assertEquals(2, result.totalStations)

        val cuenca = result.stationsByProvince["16"]
        assertNotNull(cuenca)
        assertEquals(1, cuenca!!.size)
        val hub = cuenca.first()
        assertEquals("Hub Cuenca Mirador", hub.name)
        assertEquals("Zunder", hub.operatorName)
        assertEquals("Avda. del Mediterráneo 10", hub.address)
        assertEquals("Cuenca", hub.municipality)
        assertEquals("16004", hub.postalCode)
        assertTrue(hub.is24Hours)
        assertTrue(hub.supportsBankCard)
        assertEquals(180.0, hub.maxPowerKw, 0.01)
        assertEquals(EvPowerTier.ULTRA_FAST, hub.powerTier)
        assertEquals(3, hub.totalSockets)
        assertEquals(2, hub.connectors.size)
        assertEquals(EvConnectorType.CCS2, hub.connectors[0].type)
        assertEquals(2, hub.connectors[0].count)
        assertEquals(listOf("ES*ZUN*E0001", "ES*ZUN*E0002"), hub.evseIds)

        val balears = result.stationsByProvince["07"]
        assertNotNull(balears)
        assertEquals(1, balears!!.size)
        assertEquals("07011", balears.first().postalCode)
        assertEquals(EvPowerTier.STANDARD, balears.first().powerTier)
    }

    @Test
    fun resolveProvinceCode_handlesFourDigitPostcodesAndInvertedProvinceNames() {
        assertEquals("07", NapDatexXmlParser.resolveProvinceCode("7011", ""))
        assertEquals("16", NapDatexXmlParser.resolveProvinceCode("16002", ""))
        assertEquals("07", NapDatexXmlParser.resolveProvinceCode("", "Balears, Illes"))
        assertEquals("15", NapDatexXmlParser.resolveProvinceCode("", "Coruña, A"))
        assertEquals("26", NapDatexXmlParser.resolveProvinceCode("", "Rioja, La"))
        assertEquals("46", NapDatexXmlParser.resolveProvinceCode("", "Valencia/València"))
        assertEquals("01", NapDatexXmlParser.resolveProvinceCode("", "Araba/Álava"))
        assertEquals("03", NapDatexXmlParser.resolveProvinceCode("", "Alicante/Alacant"))
    }

    @Test
    fun evStationCacheManager_partitionsProvincesAndRespects24HourTtl() = runTest {
        val cache = EvStationCacheManager(tempFolder.root)
        val t0 = 1_700_000_000_000L
        val cuencaStation = sampleStation("ev1", "Cuenca Hub", "16", 40.07, -2.13, 150.0, card = true)

        cache.saveAllProvinces(
            publicationDate = "16/12/2026 10:16",
            stationsByProvince = mapOf("16" to listOf(cuencaStation)),
            fetchedAtEpochMs = t0
        )

        val validCuenca = cache.readProvinceIfValid("16", nowEpochMs = t0 + 23L * 60L * 60L * 1000L)
        assertNotNull(validCuenca)
        assertEquals(1, validCuenca!!.stations.size)
        assertEquals("16/12/2026 10:16", validCuenca.publicationDate)

        // Provincia sin estaciones también queda cacheada como lista vacía válida
        val validEmpty = cache.readProvinceIfValid("52", nowEpochMs = t0 + 1_000L)
        assertNotNull(validEmpty)
        assertTrue(validEmpty!!.stations.isEmpty())

        // Tras 25h caduca pero readProvinceAny sirve como respaldo offline
        assertNull(cache.readProvinceIfValid("16", nowEpochMs = t0 + 25L * 60L * 60L * 1000L))
        assertNotNull(cache.readProvinceAny("16"))
    }

    @Test
    fun evMetricsUtils_filtersByPowerConnectorCardAndSortsProperly() {
        val ref = ReferenceLocation.CuencaCapital
        val stations = listOf(
            sampleStation("fast-card", "Zunder Cuenca", "16", 40.072, -2.140, 180.0, EvConnectorType.CCS2, card = true),
            sampleStation("slow-near", "Ahorramas AC", "16", 40.0705, -2.1375, 22.0, EvConnectorType.TYPE_2, card = false),
            sampleStation("far-ultra", "Motilla 300", "16", 39.563, -1.912, 300.0, EvConnectorType.CCS2, card = true)
        )

        val derivedAll10Km = EvMetricsUtils.computeDerived(
            rawStations = stations,
            referenceLocation = ref,
            radiusFilter = RadiusFilter.KM_10,
            powerFilter = EvPowerFilter.ALL,
            connectorFilter = EvConnectorFilter.ALL,
            onlyCardPayment = false,
            favoriteIds = setOf("slow-near"),
            searchQuery = "",
            onlyFavorites = false,
            sortOrder = EvRankingSortOrder.POWER
        )

        assertEquals(2, derivedAll10Km.stationsInRadius.size)
        assertEquals("fast-card", derivedAll10Km.filteredRankingStations.first().station.id)
        assertEquals(180.0, derivedAll10Km.summary!!.maxPowerKw, 0.01)
        assertEquals(1, derivedAll10Km.summary!!.fastStationCount)

        val derivedCardCcs = EvMetricsUtils.computeDerived(
            rawStations = stations,
            referenceLocation = ref,
            radiusFilter = RadiusFilter.ALL_PROVINCE,
            powerFilter = EvPowerFilter.ULTRA_150_PLUS,
            connectorFilter = EvConnectorFilter.CCS2,
            onlyCardPayment = true,
            favoriteIds = emptySet(),
            searchQuery = "",
            onlyFavorites = false,
            sortOrder = EvRankingSortOrder.DISTANCE
        )

        assertEquals(2, derivedCardCcs.stationsInRadius.size)
        assertEquals("fast-card", derivedCardCcs.filteredRankingStations.first().station.id)
        assertEquals("far-ultra", derivedCardCcs.filteredRankingStations[1].station.id)
    }

    @Test
    fun fastXmlScanner_handlesTinyBuffersEntitiesCommentsAndCdata() {
        val trickyXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <!-- Comentario previo con <tag> falso -->
            <d2:payload xmlns:d2="http://datex2.eu/schema/3/d2Payload">
                <com:publicationTime>2026-12-16T16:45:00+01:00</com:publicationTime>
                <egi:energyInfrastructureTable id="ELECTROLINERAS">
                    <egi:energyInfrastructureSite id="SITE-99" version="">
                        <fac:name><com:values><com:value lang="es">Cargador  Iberdrola &amp;  &#xD3;ptimo</com:value></com:values></fac:name>
                        <fac:accessibility xsi:nil="true" />
                        <fac:operatingHours xsi:type="fac:OperatingHoursSpecification" id="Horario habitual" version="">
                            <fac:label>Lunes (00:00 - 23:59) Martes (00:00 - 23:59) Miercoles (00:00 - 23:59) Jueves (00:00 - 23:59) Viernes (00:00 - 23:59) Sabado (00:00 - 23:59) Domingo (00:00 - 23:59)</fac:label>
                        </fac:operatingHours>
                        <fac:locationReference xsi:type="loc:PointLocation">
                            <loc:facilityLocation>
                                <locx:address>
                                    <locx:postcode>16001</locx:postcode>
                                    <locx:addressLine order="1"><locx:text><com:values><com:value lang="es"><![CDATA[Dirección: C/ Carretería & Plaza Mayor, 1]]></com:value></com:values></locx:text></locx:addressLine>
                                    <locx:addressLine order="2"><locx:text><com:values><com:value lang="es">Municipio: Cuenca</com:value></com:values></locx:text></locx:addressLine>
                                    <locx:addressLine order="3"><locx:text><com:values><com:value lang="es">Provincia: Cuenca</com:value></com:values></locx:text></locx:addressLine>
                                </locx:address>
                            </loc:facilityLocation>
                            <loc:coordinatesForDisplay>
                                <loc:latitude>40.0704</loc:latitude>
                                <loc:longitude>-2.1374</loc:longitude>
                            </loc:coordinatesForDisplay>
                        </fac:locationReference>
                        <fac:operator id="ES*IBE"><fac:name><com:values><com:value lang="es">Iberdrola   Clientes</com:value></com:values></fac:name></fac:operator>
                        <egi:energyInfrastructureStation id="SITE-99_1">
                            <egi:refillPoint id="RP1">
                                <fac:name><com:values><com:value lang="es">ES*IBE*E999</com:value></com:values></fac:name>
                                <egi:connector>
                                    <egi:connectorType>iec62196T2COMBO</egi:connectorType>
                                    <egi:chargingMode>mode4DC</egi:chargingMode>
                                    <egi:maxPowerAtSocket>50000.0</egi:maxPowerAtSocket>
                                </egi:connector>
                            </egi:refillPoint>
                        </egi:energyInfrastructureStation>
                    </egi:energyInfrastructureSite>
                </egi:energyInfrastructureTable>
            </d2:payload>
        """.trimIndent()

        // Usamos el buffer mínimo (64 chars) para forzar decenas de cortes entre tags y atributos
        val result = NapDatexXmlParser.parseReader(StringReader(trickyXml), bufferSize = 64)

        assertEquals("16/12/2026 16:45", result.publicationDate)
        val cuenca = result.stationsByProvince["16"]
        assertNotNull(cuenca)
        assertEquals(1, cuenca!!.size)
        val station = cuenca.first()
        assertEquals("SITE-99", station.id)
        assertEquals("Cargador Iberdrola & Óptimo", station.name)
        assertEquals("Iberdrola Clientes", station.operatorName)
        assertEquals("C/ Carretería & Plaza Mayor, 1", station.address)
        assertTrue(station.is24Hours)
        assertEquals(50.0, station.maxPowerKw, 0.01)
        assertEquals(listOf("ES*IBE*E999"), station.evseIds)
    }

    @Test
    fun provinceMirrorJsonParsingAndFreshness_matchSyncScriptSchema() = runTest {
        val sampleMirrorJson = """
            {"publicationDate":"16/12/2026 10:16","generatedAtUtc":"2026-12-16T18:52:04Z","provinceCode":"16","stations":[{"id":"2024000402","name":"CU-BETETA-001","operatorName":"IBERDROLA CLIENTES S.A.U","address":"Picazo,0","municipality":"Beteta","provinceCode":"16","postalCode":"16870","schedule":"24 horas (L-D)","is24Hours":true,"latitude":40.57241,"longitude":-2.07737,"connectors":[{"type":"TYPE_2","powerKw":22.0,"isDc":false,"count":2,"voltage":400,"maxCurrent":32}],"evseIds":["ES*IBE*E0001"],"authMethods":["APPS","RFID"],"lastUpdated":"19/01/2024 00:09"}]}
        """.trimIndent()

        val payload = NapDgtApiClient.parseProvinceMirrorJson(sampleMirrorJson)
        assertEquals("16/12/2026 10:16", payload.publicationDate)
        assertEquals("16", payload.provinceCode)
        assertEquals(1, payload.stations.size)
        val station = payload.stations.first()
        assertEquals("CU-BETETA-001", station.name)
        assertEquals(22.0, station.maxPowerKw, 0.01)
        assertEquals(2, station.totalSockets)
        assertEquals(listOf("ES*IBE*E0001"), station.evseIds)
        assertTrue(station.is24Hours)

        val generatedMs = java.time.Instant.parse("2026-12-16T18:52:04Z").toEpochMilli()
        assertTrue(NapDgtApiClient.isMirrorFresh("2026-12-16T18:52:04Z", nowEpochMs = generatedMs + 24L * 3600_000L))
        assertFalse(NapDgtApiClient.isMirrorFresh("2026-12-16T18:52:04Z", nowEpochMs = generatedMs + 49L * 3600_000L))

        val cache = EvStationCacheManager(tempFolder.root)
        val t0 = 1_700_000_000_000L
        cache.saveSingleProvince("16", payload.publicationDate, payload.stations, fetchedAtEpochMs = t0)
        val cached = cache.readProvinceIfValid("16", nowEpochMs = t0 + 10_000L)
        assertNotNull(cached)
        assertEquals(1, cached!!.stations.size)
        assertEquals("CU-BETETA-001", cached.stations.first().name)
    }

    @Test
    fun energyModeAndReveStatus_behaveAsExpected() {
        assertEquals(EnergyMode.EV, EnergyMode.FUEL.toggled())
        assertEquals(EnergyMode.FUEL, EnergyMode.EV.toggled())
        assertEquals(ReveEvseAvailability.AVAILABLE, ReveEvseAvailability.fromApiValue("available"))
        assertEquals(ReveEvseAvailability.CHARGING, ReveEvseAvailability.fromApiValue("CHARGING"))
        assertEquals(ReveEvseAvailability.UNKNOWN, ReveEvseAvailability.fromApiValue("other"))
        assertFalse(EnergyMode.FUEL == EnergyMode.EV)
    }

    private fun sampleStation(
        id: String,
        name: String,
        provinceCode: String,
        lat: Double,
        lon: Double,
        powerKw: Double,
        connectorType: EvConnectorType = EvConnectorType.CCS2,
        card: Boolean = false
    ): EvStation = EvStation(
        id = id,
        name = name,
        operatorName = "Operador",
        address = "Calle Ejemplo 1",
        municipality = "Cuenca",
        provinceCode = provinceCode,
        postalCode = "16001",
        schedule = "24 horas",
        is24Hours = true,
        latitude = lat,
        longitude = lon,
        connectors = listOf(
            EvConnectorGroup(
                type = connectorType,
                powerKw = powerKw,
                isDc = connectorType.isDcTypical,
                count = 2
            )
        ),
        authMethods = if (card) listOf(EvAuthMethod.APPS, EvAuthMethod.CREDIT_CARD) else listOf(EvAuthMethod.APPS)
    )
}
