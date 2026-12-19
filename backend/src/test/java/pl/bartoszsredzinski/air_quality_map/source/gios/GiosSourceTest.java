package pl.bartoszsredzinski.air_quality_map.source.gios;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import pl.bartoszsredzinski.air_quality_map.measurement.Parameter;
import pl.bartoszsredzinski.air_quality_map.source.ParameterReading;
import pl.bartoszsredzinski.air_quality_map.source.SourceFetchException;
import pl.bartoszsredzinski.air_quality_map.source.StationReading;
import pl.bartoszsredzinski.air_quality_map.station.SourceType;
import pl.bartoszsredzinski.air_quality_map.support.MutableClock;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static pl.bartoszsredzinski.air_quality_map.source.gios.GiosStubs.API_PREFIX;
import static pl.bartoszsredzinski.air_quality_map.source.gios.GiosStubs.badRequest;
import static pl.bartoszsredzinski.air_quality_map.source.gios.GiosStubs.ok;
import static pl.bartoszsredzinski.air_quality_map.source.gios.GiosStubs.sensor;
import static pl.bartoszsredzinski.air_quality_map.source.gios.GiosStubs.sensorsPage;
import static pl.bartoszsredzinski.air_quality_map.source.gios.GiosStubs.station;
import static pl.bartoszsredzinski.air_quality_map.source.gios.GiosStubs.stationsPage;
import static pl.bartoszsredzinski.air_quality_map.source.gios.GiosStubs.status;

/**
 * Adapter od początku do końca na WireMock: stacje, stanowiska i pomiary z prawdziwych fixture'ów.
 * Czas fixture'ów: najnowsza etykieta to 2026-12-02 23:00 czasu lokalnego (22:00 UTC).
 */
class GiosSourceTest{

    private static final String STATIONS = "/station/findAll?page=0&size=1000";
    private static final String UNIT = "µg/m³";
    private static final Instant NEWEST_HOUR = Instant.parse("2026-12-02T22:00:00Z");

    @RegisterExtension
    static WireMockExtension wireMock = WireMockExtension.newInstance().options(wireMockConfig().dynamicPort()).build();

    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-02T22:30:00Z"));

    @BeforeEach
    void stubStationsWithRealSensorsAndMeasurements(){
        ok(wireMock, STATIONS, stationsPage(1, station(11, "Czerniawa", "50.912475", "15.312190"), station(16, "Dzierżoniów, ul. Piłsudskiego", "50.732817", "16.648050")));
        ok(wireMock, "/station/sensors/11?page=0&size=200", GiosFixtures.read("sensors-station-11.json"));
        ok(wireMock, "/station/sensors/16?page=0&size=200", GiosFixtures.read("sensors-station-16.json"));
        ok(wireMock, "/data/getData/50?size=6", GiosFixtures.read("data-sensor-50.json"));
        ok(wireMock, "/data/getData/52?size=6", GiosFixtures.read("data-sensor-52.json"));
        ok(wireMock, "/data/getData/54?size=6", GiosFixtures.read("data-sensor-54.json"));
        ok(wireMock, "/data/getData/101?size=6", GiosFixtures.read("data-sensor-101.json"));
    }

    private GiosSource source(String... overrides){
        GiosProperties properties = GiosTestProperties.bindFast(wireMock.baseUrl() + API_PREFIX, overrides);
        GiosClientConfig config = new GiosClientConfig();
        GiosApiClient client = new GiosApiClient(config.giosRestClient(properties), config.giosRetryTemplate(properties), properties.stationPageSize(),
                new GiosManualSensors(properties.sensorCacheTtl(), clock));

        return new GiosSource(client, properties, clock);
    }

    private static Map<String, StationReading> byExternalId(List<StationReading> stations){
        return stations.stream().collect(Collectors.toMap(StationReading::externalId, Function.identity()));
    }

    private static Map<Parameter, List<ParameterReading>> byParameter(StationReading station){
        return station.readings().stream().collect(Collectors.groupingBy(ParameterReading::parameter));
    }

    private void verifyRequestCount(int expected, String pathRegex){
        wireMock.verify(expected, getRequestedFor(urlPathMatching(API_PREFIX + pathRegex)));
    }

    @Test
    void identifiesItselfAsAReferenceSource(){
        GiosSource source = source();

        assertThat(source.id()).isEqualTo("gios");
        assertThat(source.type()).isEqualTo(SourceType.REFERENCE);
    }

    @Test
    void mapsStationsAndTheirMeasurements(){
        Map<String, StationReading> stations = byExternalId(source().fetch());

        assertThat(stations).containsOnlyKeys("11", "16");
        StationReading czerniawa = stations.get("11");
        assertThat(czerniawa.name()).isEqualTo("Czerniawa");
        assertThat(czerniawa.lat()).isEqualTo(50.912475);
        assertThat(czerniawa.lon()).isEqualTo(15.31219);
        assertThat(stations.get("16").name()).isEqualTo("Dzierżoniów, ul. Piłsudskiego");

        // stacja 11: NO2 (6 godzin), O3 (6), PM10 (5, bo najnowsza godzina ma wartość null)
        Map<Parameter, List<ParameterReading>> readings = byParameter(czerniawa);
        assertThat(readings).containsOnlyKeys(Parameter.NO2, Parameter.O3, Parameter.PM10);
        assertThat(readings.get(Parameter.NO2)).hasSize(6);
        assertThat(readings.get(Parameter.O3)).hasSize(6);
        assertThat(readings.get(Parameter.PM10)).hasSize(5);
        assertThat(readings.get(Parameter.NO2)).contains(new ParameterReading(Parameter.NO2, 2.4, UNIT, NEWEST_HOUR));
        assertThat(readings.get(Parameter.O3)).contains(new ParameterReading(Parameter.O3, 82.0, UNIT, Instant.parse("2026-12-02T17:00:00Z")));
    }

    @Test
    void skipsHoursWithoutAValue(){
        StationReading dzierzoniow = byExternalId(source().fetch()).get("16");

        assertThat(dzierzoniow.readings()).hasSize(5);
        assertThat(dzierzoniow.readings()).extracting(ParameterReading::measuredAt).doesNotContain(NEWEST_HOUR);
        assertThat(dzierzoniow.readings()).contains(new ParameterReading(Parameter.PM10, 146.6, UNIT, Instant.parse("2026-12-02T21:00:00Z")));
    }

    // NO (49) i NOx (51) ze stacji 11 nie należą do EAQI: nie zapisujemy ich i nie odpytujemy ich stanowisk.
    @Test
    void doesNotQueryIndicatorsOutsideEaqi(){
        source().fetch();

        verifyRequestCount(0, "/data/getData/(49|51)");
        verifyRequestCount(1, "/data/getData/50");
        verifyRequestCount(1, "/data/getData/52");
        verifyRequestCount(1, "/data/getData/54");
        verifyRequestCount(1, "/data/getData/101");
    }

    @Test
    void requestsTheConfiguredNumberOfReadingsPerSensor(){
        ok(wireMock, "/data/getData/50?size=3", GiosFixtures.read("data-sensor-50.json"));
        ok(wireMock, "/data/getData/52?size=3", GiosFixtures.read("data-sensor-52.json"));
        ok(wireMock, "/data/getData/54?size=3", GiosFixtures.read("data-sensor-54.json"));
        ok(wireMock, "/data/getData/101?size=3", GiosFixtures.read("data-sensor-101.json"));

        source("readings-per-sensor", "3").fetch();

        wireMock.verify(4, getRequestedFor(urlPathMatching(API_PREFIX + "/data/getData/\\d+")).withQueryParam("size", equalTo("3")));
    }

    // Stanowiska manualne (np. stacja 9177) nie mają bieżących pomiarów (HTTP 400), ale stacja istnieje.
    @Test
    void keepsAStationWhoseSensorsAreAllManual(){
        ok(wireMock, STATIONS, stationsPage(1, station(9177, "Głogów, ul. Wita Stwosza", "51.66", "16.07")));
        ok(wireMock, "/station/sensors/9177?page=0&size=200", sensorsPage(1, sensor(14795, "PM10"), sensor(14796, "Pb(PM10)")));
        badRequest(wireMock, "/data/getData/14795?size=6", GiosFixtures.read("manual-sensor-error.json"));

        List<StationReading> stations = source().fetch();

        assertThat(stations).hasSize(1);
        assertThat(stations.get(0).externalId()).isEqualTo("9177");
        assertThat(stations.get(0).readings()).isEmpty();
    }

    @Test
    void doesNotAskAgainAboutManualSensorsUntilTheyExpire(){
        ok(wireMock, STATIONS, stationsPage(1, station(9177, "Głogów, ul. Wita Stwosza", "51.66", "16.07")));
        ok(wireMock, "/station/sensors/9177?page=0&size=200", sensorsPage(1, sensor(14795, "PM10")));
        badRequest(wireMock, "/data/getData/14795?size=6", GiosFixtures.read("manual-sensor-error.json"));
        GiosSource source = source("sensor-cache-ttl", "1h");

        source.fetch();
        List<StationReading> second = source.fetch();

        verifyRequestCount(1, "/data/getData/14795");
        assertThat(second).singleElement()
                .satisfies(station -> assertThat(station.readings()).isEmpty());

        clock.advance(Duration.ofHours(1));
        source.fetch();
        verifyRequestCount(2, "/data/getData/14795");
    }

    @Test
    void keepsAStationWithOnlyUnsupportedIndicators(){
        ok(wireMock, STATIONS, stationsPage(1, station(5, "Tylko CO", "50.0", "19.0")));
        ok(wireMock, "/station/sensors/5?page=0&size=200", sensorsPage(1, sensor(70, "CO"), sensor(71, "NO"), sensor(72, "C6H6")));

        List<StationReading> stations = source().fetch();

        assertThat(stations).hasSize(1);
        assertThat(stations.get(0).readings()).isEmpty();
        verifyRequestCount(0, "/data/getData/\\d+");
    }

    @Test
    void keepsOtherSensorsWhenOneSensorFailsPermanently(){
        status(wireMock, "/data/getData/50?size=6", 500);

        StationReading czerniawa = byExternalId(source().fetch()).get("11");

        assertThat(byParameter(czerniawa)).containsOnlyKeys(Parameter.O3, Parameter.PM10);
        // pierwsza próba i jedno ponowienie
        verifyRequestCount(2, "/data/getData/50");
    }

    @Test
    void keepsTheStationWithoutReadingsWhenItsSensorListFails(){
        status(wireMock, "/station/sensors/11?page=0&size=200", 500);

        Map<String, StationReading> stations = byExternalId(source().fetch());

        assertThat(stations).containsOnlyKeys("11", "16");
        assertThat(stations.get("11").readings()).isEmpty();
        assertThat(stations.get("16").readings()).hasSize(5);
    }

    @Test
    void failsWhenTheStationListIsUnavailable(){
        status(wireMock, STATIONS, 503);

        assertThatThrownBy(() -> source().fetch()).isInstanceOf(SourceFetchException.class)
                .hasCauseInstanceOf(GiosApiException.class);
    }

    @Test
    void skipsAStationWithUnreadableCoordinatesButReturnsTheOthers(){
        ok(wireMock, STATIONS, stationsPage(1, station(11, "Czerniawa", "50.912475", "15.312190"), station(99, "Zepsuta", "abc", "15.0")));

        Map<String, StationReading> stations = byExternalId(source().fetch());

        assertThat(stations).containsOnlyKeys("11");
    }

    @Test
    void cachesSensorListsBetweenFetchesUntilTheyExpire(){
        GiosSource source = source("sensor-cache-ttl", "1h");

        source.fetch();
        source.fetch();
        verifyRequestCount(1, "/station/sensors/11");
        verifyRequestCount(1, "/station/sensors/16");
        // pomiary pobieramy za każdym razem
        verifyRequestCount(2, "/data/getData/50");

        clock.advance(Duration.ofHours(1));
        source.fetch();
        verifyRequestCount(2, "/station/sensors/11");
        verifyRequestCount(3, "/data/getData/50");
    }

    @Test
    void fetchesEveryStationWithManyStationsAndLimitedConcurrency(){
        String[] stationJson = new String[30];
        for(int i = 0; i < stationJson.length; i++){
            long id = 1000 + i;
            stationJson[i] = station(id, "Stacja " + id, "50.0", "19.0");
            ok(wireMock, "/station/sensors/" + id + "?page=0&size=200", sensorsPage(1, sensor(5000 + i, "PM10")));
            ok(wireMock, "/data/getData/" + (5000 + i) + "?size=6", GiosFixtures.read("data-sensor-101.json"));
        }
        ok(wireMock, STATIONS, stationsPage(1, stationJson));

        List<StationReading> stations = source("concurrency", "3").fetch();

        assertThat(stations).hasSize(30);
        assertThat(stations).allSatisfy(s -> assertThat(s.readings()).hasSize(5));
        assertThat(stations).extracting(StationReading::externalId).startsWith("1000", "1001", "1002").endsWith("1029");
    }
}
