package pl.bartoszsredzinski.air_quality_map.source.gios;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.web.client.HttpServerErrorException;

import pl.bartoszsredzinski.air_quality_map.support.MutableClock;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static pl.bartoszsredzinski.air_quality_map.source.gios.GiosStubs.API_PREFIX;
import static pl.bartoszsredzinski.air_quality_map.source.gios.GiosStubs.badRequest;
import static pl.bartoszsredzinski.air_quality_map.source.gios.GiosStubs.ok;
import static pl.bartoszsredzinski.air_quality_map.source.gios.GiosStubs.sensor;
import static pl.bartoszsredzinski.air_quality_map.source.gios.GiosStubs.sensorsPage;
import static pl.bartoszsredzinski.air_quality_map.source.gios.GiosStubs.station;
import static pl.bartoszsredzinski.air_quality_map.source.gios.GiosStubs.stationsPage;
import static pl.bartoszsredzinski.air_quality_map.source.gios.GiosStubs.status;

class GiosApiClientTest{

    @RegisterExtension
    static WireMockExtension wireMock = WireMockExtension.newInstance().options(wireMockConfig().dynamicPort()).build();

    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-02T10:00:00Z"));

    private GiosApiClient client(String... overrides){
        GiosProperties properties = GiosTestProperties.bindFast(wireMock.baseUrl() + API_PREFIX, overrides);
        GiosClientConfig config = new GiosClientConfig();

        return new GiosApiClient(config.giosRestClient(properties), config.giosRetryTemplate(properties), properties.stationPageSize(),
                new GiosManualSensors(properties.sensorCacheTtl(), clock));
    }

    private void verifyRequests(int expected, String path){
        wireMock.verify(expected, getRequestedFor(urlEqualTo(API_PREFIX + path)));
    }

    @Test
    void fetchesAllStationPages(){
        ok(wireMock, "/station/findAll?page=0&size=1000", stationsPage(2, station(1, "A", "50.0", "19.0"), station(2, "B", "51.0", "20.0")));
        ok(wireMock, "/station/findAll?page=1&size=1000", stationsPage(2, station(3, "C", "52.0", "21.0")));

        List<GiosDto.Station> stations = client().fetchStations();

        assertThat(stations).extracting(GiosDto.Station::id, GiosDto.Station::name, GiosDto.Station::lat, GiosDto.Station::lon)
                .containsExactly(tuple(1L, "A", "50.0", "19.0"), tuple(2L, "B", "51.0", "20.0"), tuple(3L, "C", "52.0", "21.0"));
    }

    @Test
    void usesConfiguredStationPageSize(){
        ok(wireMock, "/station/findAll?page=0&size=500", stationsPage(1, station(1, "A", "50.0", "19.0")));

        client("station-page-size", "500").fetchStations();

        verifyRequests(1, "/station/findAll?page=0&size=500");
    }

    @Test
    void readsSensorsFromARealResponse(){
        ok(wireMock, "/station/sensors/11?page=0&size=200", GiosFixtures.read("sensors-station-11.json"));

        List<GiosDto.Sensor> sensors = client().fetchSensors(11);

        assertThat(sensors).extracting(GiosDto.Sensor::id, GiosDto.Sensor::indicatorCode)
                .containsExactly(tuple(49L, "NO"), tuple(50L, "NO2"), tuple(51L, "NOx"), tuple(52L, "O3"), tuple(54L, "PM10"));
    }

    // Stacja z wieloma wskaźnikami ma ponad 20 stanowisk, a domyślna strona API to 20.
    @Test
    void fetchesAllSensorPages(){
        ok(wireMock, "/station/sensors/7?page=0&size=200", sensorsPage(2, sensor(1, "PM10"), sensor(2, "NO2")));
        ok(wireMock, "/station/sensors/7?page=1&size=200", sensorsPage(2, sensor(3, "O3")));

        assertThat(client().fetchSensors(7)).extracting(GiosDto.Sensor::id).containsExactly(1L, 2L, 3L);
    }

    @Test
    void readsMeasurementsFromARealResponseIncludingNullValue(){
        ok(wireMock, "/data/getData/54?size=6", GiosFixtures.read("data-sensor-54.json"));

        List<GiosDto.Measurement> measurements = client().fetchMeasurements(54, 6);

        assertThat(measurements).hasSize(6);
        assertThat(measurements.get(0).date()).isEqualTo("2026-12-02 23:00:00");
        assertThat(measurements.get(0).value()).isNull();
        assertThat(measurements.get(1).date()).isEqualTo("2026-12-02 22:00:00");
        assertThat(measurements.get(1).value()).isEqualTo(4.7);
    }

    @Test
    void requestsTheRequestedNumberOfMeasurements(){
        ok(wireMock, "/data/getData/50?size=3", GiosFixtures.read("data-sensor-50.json"));

        client().fetchMeasurements(50, 3);

        verifyRequests(1, "/data/getData/50?size=3");
    }

    // Stanowisko manualne: API odpowiada 400 z kodem API-ERR-100003. To normalna sytuacja, nie błąd,
    // i nie ma sensu jej ponawiać.
    @Test
    void treatsManualSensorAsHavingNoCurrentMeasurements(){
        badRequest(wireMock, "/data/getData/14795?size=6", GiosFixtures.read("manual-sensor-error.json"));

        assertThat(client().fetchMeasurements(14795, 6)).isEmpty();
        verifyRequests(1, "/data/getData/14795?size=6");
    }

    // Takich stanowisk jest ponad jedna czwarta, więc pytanie o nie w każdym cyklu to stracone zapytania.
    @Test
    void doesNotAskAgainAboutAManualSensor(){
        badRequest(wireMock, "/data/getData/14795?size=6", GiosFixtures.read("manual-sensor-error.json"));
        GiosApiClient client = client();

        assertThat(client.fetchMeasurements(14795, 6)).isEmpty();
        assertThat(client.fetchMeasurements(14795, 6)).isEmpty();

        verifyRequests(1, "/data/getData/14795?size=6");
    }

    @Test
    void asksAgainAboutAManualSensorOnceTheMemoryExpires(){
        badRequest(wireMock, "/data/getData/14795?size=6", GiosFixtures.read("manual-sensor-error.json"));
        GiosApiClient client = client("sensor-cache-ttl", "1h");

        client.fetchMeasurements(14795, 6);
        clock.advance(Duration.ofMinutes(59));
        client.fetchMeasurements(14795, 6);
        verifyRequests(1, "/data/getData/14795?size=6");

        clock.advance(Duration.ofMinutes(1));
        client.fetchMeasurements(14795, 6);
        verifyRequests(2, "/data/getData/14795?size=6");
    }

    @Test
    void remembersEachManualSensorSeparately(){
        badRequest(wireMock, "/data/getData/14795?size=6", GiosFixtures.read("manual-sensor-error.json"));
        badRequest(wireMock, "/data/getData/14796?size=6", GiosFixtures.read("manual-sensor-error.json"));
        GiosApiClient client = client();

        client.fetchMeasurements(14795, 6);
        client.fetchMeasurements(14796, 6);

        verifyRequests(1, "/data/getData/14795?size=6");
        verifyRequests(1, "/data/getData/14796?size=6");
    }

    @Test
    void keepsAskingAboutAnAutomaticSensor(){
        ok(wireMock, "/data/getData/50?size=6", GiosFixtures.read("data-sensor-50.json"));
        GiosApiClient client = client();

        client.fetchMeasurements(50, 6);
        client.fetchMeasurements(50, 6);

        verifyRequests(2, "/data/getData/50?size=6");
    }

    @Test
    void doesNotRememberASensorAfterAnotherBadRequest(){
        badRequest(wireMock, "/data/getData/5?size=6", "{\"error_code\":\"API-ERR-000001\",\"error_reason\":\"something else\"}");
        GiosApiClient client = client();

        assertThatThrownBy(() -> client.fetchMeasurements(5, 6)).isInstanceOf(GiosApiException.class);
        assertThatThrownBy(() -> client.fetchMeasurements(5, 6)).isInstanceOf(GiosApiException.class);

        verifyRequests(2, "/data/getData/5?size=6");
    }

    @Test
    void otherBadRequestIsAnError(){
        badRequest(wireMock, "/data/getData/5?size=6", "{\"error_code\":\"API-ERR-000001\",\"error_reason\":\"something else\"}");

        assertThatThrownBy(() -> client().fetchMeasurements(5, 6)).isInstanceOf(GiosApiException.class);
    }

    @Test
    void exhaustedRetriesBecomeApiExceptionWithTheOriginalCause(){
        status(wireMock, "/data/getData/5?size=6", 503);

        assertThatThrownBy(() -> client().fetchMeasurements(5, 6)).isInstanceOf(GiosApiException.class)
                .hasCauseInstanceOf(HttpServerErrorException.class);
        // pierwsza próba i jedno ponowienie (retry.max-retries=1)
        verifyRequests(2, "/data/getData/5?size=6");
    }

    @Test
    void responseWithoutTheListIsAnError(){
        ok(wireMock, "/station/findAll?page=0&size=1000", "{\"totalPages\":1}");

        assertThatThrownBy(() -> client().fetchStations()).isInstanceOf(GiosApiException.class);
    }
}
