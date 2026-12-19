package pl.bartoszsredzinski.air_quality_map.ingest;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import pl.bartoszsredzinski.air_quality_map.measurement.MeasurementRepository;
import pl.bartoszsredzinski.air_quality_map.measurement.Parameter;
import pl.bartoszsredzinski.air_quality_map.source.SourceFetchException;
import pl.bartoszsredzinski.air_quality_map.source.StationReading;
import pl.bartoszsredzinski.air_quality_map.station.SourceType;
import pl.bartoszsredzinski.air_quality_map.station.StationRepository;
import pl.bartoszsredzinski.air_quality_map.support.MutableClock;
import pl.bartoszsredzinski.air_quality_map.support.SqliteIntegrationTest;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.spy;
import static pl.bartoszsredzinski.air_quality_map.ingest.FakeSource.reading;
import static pl.bartoszsredzinski.air_quality_map.ingest.FakeSource.station;
import static pl.bartoszsredzinski.air_quality_map.ingest.IngestResult.Status.FAILED;
import static pl.bartoszsredzinski.air_quality_map.ingest.IngestResult.Status.SUCCESS;

class IngestServiceTest extends SqliteIntegrationTest{

    private static final Instant NOW = Instant.parse("2026-01-02T12:00:00Z");
    private static final Instant TEN = Instant.parse("2026-01-02T10:00:00Z");
    private static final Instant ELEVEN = Instant.parse("2026-01-02T11:00:00Z");

    @Autowired
    private StationRepository stationRepository;

    @Autowired
    private MeasurementRepository measurementRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private IngestService contextService;

    @Autowired
    private ApplicationContext context;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final MutableClock clock = new MutableClock(NOW);

    private final ReadingFilter filter = new ReadingFilter(new IngestProperties(new IngestProperties.Bounds(49.0, 55.0, 14.0, 25.0), Map.of()));

    @Test
    void storesStationsAndMeasurementsWithTheTimeOfTheFetch(){
        FakeSource gios = new FakeSource("gios", SourceType.REFERENCE).serves(
                station("1", 50.06, 19.94, reading(Parameter.PM10, 21.5, TEN), reading(Parameter.NO2, 12.0, TEN)),
                station("2", 52.23, 21.01, reading(Parameter.PM25, 8.0, ELEVEN)));

        IngestResult result = service(gios).ingest(gios);

        assertThat(result).isEqualTo(new IngestResult("gios", SUCCESS, 2, 3, 0, 0));
        assertThat(stations()).extracting(StoredStation::sourceId, StoredStation::externalId, StoredStation::name, StoredStation::lat, StoredStation::lon, StoredStation::sourceType,
                        StoredStation::active)
                .containsExactly(tuple("gios", "1", "Station 1", 50.06, 19.94, "REFERENCE", 1), tuple("gios", "2", "Station 2", 52.23, 21.01, "REFERENCE", 1));
        assertThat(measurements()).containsExactly(new StoredMeasurement("1", "NO2", 12.0, "µg/m³", TEN.getEpochSecond(), NOW.getEpochSecond()),
                new StoredMeasurement("1", "PM10", 21.5, "µg/m³", TEN.getEpochSecond(), NOW.getEpochSecond()),
                new StoredMeasurement("2", "PM25", 8.0, "µg/m³", ELEVEN.getEpochSecond(), NOW.getEpochSecond()));
    }

    @Test
    void storesTheTypeOfTheSource(){
        FakeSource sensors = new FakeSource("sensor", SourceType.LOW_COST).serves(station("a", 52.0, 20.0, reading(Parameter.PM25, 5.0, TEN)));

        service(sensors).ingest(sensors);

        assertThat(stations()).extracting(StoredStation::sourceId, StoredStation::sourceType)
                .containsExactly(tuple("sensor", "LOW_COST"));
    }

    @Test
    void storesStationWithoutReadings(){
        FakeSource gios = new FakeSource("gios", SourceType.REFERENCE).serves(station("1", 50.0, 19.0));

        IngestResult result = service(gios).ingest(gios);

        assertThat(result).isEqualTo(new IngestResult("gios", SUCCESS, 1, 0, 0, 0));
        assertThat(stations()).hasSize(1);
        assertThat(measurements()).isEmpty();
    }

    @Test
    void storesOnlyPlausibleData(){
        FakeSource gios = new FakeSource("gios", SourceType.REFERENCE).serves(
                station("1", 50.0, 19.0, reading(Parameter.PM10, 20.0, TEN), reading(Parameter.PM10, -3.0, ELEVEN), reading(Parameter.NO2, 99999.0, TEN)),
                station("2", 60.0, 19.0, reading(Parameter.PM10, 20.0, TEN)));

        IngestResult result = service(gios).ingest(gios);

        assertThat(result).isEqualTo(new IngestResult("gios", SUCCESS, 1, 1, 1, 2));
        assertThat(stations()).extracting(StoredStation::externalId)
                .containsExactly("1");
        assertThat(measurements()).extracting(StoredMeasurement::parameter, StoredMeasurement::value)
                .containsExactly(tuple("PM10", 20.0));
    }

    @Test
    void repeatedCycleKeepsStationIdsAndAddsOnlyNewReadings(){
        FakeSource gios = new FakeSource("gios", SourceType.REFERENCE).serves(station("1", 50.0, 19.0, reading(Parameter.PM10, 10.0, TEN)));
        IngestService service = service(gios);
        service.ingest(gios);
        List<Long> idsBefore = stations().stream()
                .map(StoredStation::id)
                .toList();

        clock.advance(Duration.ofHours(1));
        gios.serves(station("1", 50.0, 19.0, reading(Parameter.PM10, 10.0, TEN), reading(Parameter.PM10, 12.0, ELEVEN)));
        IngestResult second = service.ingest(gios);

        assertThat(second.status()).isEqualTo(SUCCESS);
        assertThat(stations()).extracting(StoredStation::id)
                .isEqualTo(idsBefore);
        assertThat(measurements()).extracting(StoredMeasurement::measuredAt, StoredMeasurement::value, StoredMeasurement::fetchedAt)
                .containsExactly(tuple(TEN.getEpochSecond(), 10.0, NOW.plus(Duration.ofHours(1))
                        .getEpochSecond()), tuple(ELEVEN.getEpochSecond(), 12.0, NOW.plus(Duration.ofHours(1))
                        .getEpochSecond()));
    }

    @Test
    void deactivatesStationsMissingFromTheSourceButKeepsTheirDataAndReactivatesThemLater(){
        StationReading first = station("1", 50.0, 19.0, reading(Parameter.PM10, 10.0, TEN));
        StationReading second = station("2", 51.0, 20.0, reading(Parameter.PM10, 20.0, TEN));
        FakeSource gios = new FakeSource("gios", SourceType.REFERENCE).serves(first, second);
        IngestService service = service(gios);
        service.ingest(gios);

        gios.serves(first);
        service.ingest(gios);

        assertThat(stations()).extracting(StoredStation::externalId, StoredStation::active)
                .containsExactly(tuple("1", 1), tuple("2", 0));
        assertThat(measurements()).extracting(StoredMeasurement::externalId, StoredMeasurement::value)
                .containsExactly(tuple("1", 10.0), tuple("2", 20.0));

        gios.serves(first, second);
        service.ingest(gios);

        assertThat(stations()).extracting(StoredStation::active)
                .containsExactly(1, 1);
    }

    @Test
    void leavesStationsOfOtherSourcesUntouched(){
        stationRepository.upsert("sensor", "9", "Citizen", 52.0, 21.0, SourceType.LOW_COST);
        FakeSource gios = new FakeSource("gios", SourceType.REFERENCE).serves(station("1", 50.0, 19.0));

        service(gios).ingest(gios);

        assertThat(stations()).extracting(StoredStation::sourceId, StoredStation::active)
                .containsExactly(tuple("gios", 1), tuple("sensor", 1));
    }

    @Test
    void unavailableSourceKeepsPreviousData(){
        FakeSource gios = new FakeSource("gios", SourceType.REFERENCE).serves(station("1", 50.0, 19.0, reading(Parameter.PM10, 10.0, TEN)));
        IngestService service = service(gios);
        service.ingest(gios);
        clock.advance(Duration.ofHours(1));

        gios.throwing(new SourceFetchException("station list unavailable"));
        IngestResult result = service.ingest(gios);

        assertThat(result).isEqualTo(IngestResult.failed("gios"));
        assertThat(stations()).extracting(StoredStation::active)
                .containsExactly(1);
        assertThat(measurements()).extracting(StoredMeasurement::fetchedAt)
                .containsExactly(NOW.getEpochSecond());
    }

    @Test
    void unexpectedExceptionOfTheSourceIsContained(){
        FakeSource gios = new FakeSource("gios", SourceType.REFERENCE).serves(station("1", 50.0, 19.0));
        IngestService service = service(gios);
        service.ingest(gios);

        gios.throwing(new IllegalStateException("bug in the adapter"));
        IngestResult result = service.ingest(gios);

        assertThat(result).isEqualTo(IngestResult.failed("gios"));
        assertThat(stations()).extracting(StoredStation::active)
                .containsExactly(1);
    }

    @Test
    void emptyFetchKeepsPreviousData(){
        FakeSource gios = new FakeSource("gios", SourceType.REFERENCE).serves(station("1", 50.0, 19.0, reading(Parameter.PM10, 10.0, TEN)));
        IngestService service = service(gios);
        service.ingest(gios);

        gios.serves();
        IngestResult result = service.ingest(gios);

        assertThat(result).isEqualTo(IngestResult.failed("gios"));
        assertThat(stations()).extracting(StoredStation::active)
                .containsExactly(1);
        assertThat(measurements()).hasSize(1);
    }

    @Test
    void rejectingEveryStationKeepsPreviousData(){
        FakeSource gios = new FakeSource("gios", SourceType.REFERENCE).serves(station("1", 50.0, 19.0, reading(Parameter.PM10, 10.0, TEN)));
        IngestService service = service(gios);
        service.ingest(gios);

        gios.serves(station("1", 70.0, 19.0, reading(Parameter.PM10, 10.0, ELEVEN)), station("2", 10.0, 10.0));
        IngestResult result = service.ingest(gios);

        assertThat(result).isEqualTo(new IngestResult("gios", FAILED, 0, 0, 2, 0));
        assertThat(stations()).extracting(StoredStation::externalId, StoredStation::lat, StoredStation::active)
                .containsExactly(tuple("1", 50.0, 1));
        assertThat(measurements()).hasSize(1);
    }

    @Test
    void failingSourceDoesNotBlockTheOthers(){
        FakeSource broken = new FakeSource("broken", SourceType.LOW_COST).throwing(new SourceFetchException("down"));
        FakeSource gios = new FakeSource("gios", SourceType.REFERENCE).serves(station("1", 50.0, 19.0, reading(Parameter.PM10, 10.0, TEN)));

        List<IngestResult> results = service(broken, gios).ingestAll();

        assertThat(results).extracting(IngestResult::sourceId, IngestResult::status)
                .containsExactly(tuple("broken", FAILED), tuple("gios", SUCCESS));
        assertThat(stations()).extracting(StoredStation::sourceId)
                .containsExactly("gios");
        assertThat(measurements()).hasSize(1);
    }

    @Test
    void rollsBackEveryChangeWhenTheWriteFails(){
        FakeSource gios = new FakeSource("gios", SourceType.REFERENCE).serves(station("1", 50.0, 19.0, reading(Parameter.PM10, 10.0, TEN)), station("2", 51.0, 20.0));
        service(gios).ingest(gios);

        // Bean z kontekstu jest opakowany w proxy (tłumaczenie wyjątków @Repository), którego Mockito nie szpieguje.
        MeasurementRepository failing = spy(new MeasurementRepository(jdbcTemplate));
        doThrow(new DataAccessResourceFailureException("disk full")).when(failing)
                .upsertAll(any());
        gios.serves(new StationReading("1", "Renamed", 50.0, 19.0, List.of(reading(Parameter.PM10, 99.0, ELEVEN))), station("3", 52.0, 21.0));
        IngestResult result = new IngestService(List.of(gios), stationRepository, failing, filter, transactionManager, clock).ingest(gios);

        assertThat(result).isEqualTo(IngestResult.failed("gios"));
        assertThat(stations()).extracting(StoredStation::externalId, StoredStation::name, StoredStation::active)
                .containsExactly(tuple("1", "Station 1", 1), tuple("2", "Station 2", 1));
        assertThat(measurements()).extracting(StoredMeasurement::value)
                .containsExactly(10.0);
    }

    @Test
    void fetchesOutsideTheTransaction(){
        AtomicBoolean transactionDuringFetch = new AtomicBoolean(true);
        FakeSource gios = new FakeSource("gios", SourceType.REFERENCE).behaving(() -> {
            transactionDuringFetch.set(TransactionSynchronizationManager.isActualTransactionActive());
            return List.of(station("1", 50.0, 19.0));
        });

        service(gios).ingest(gios);

        assertThat(gios.fetchCount()).isEqualTo(1);
        assertThat(transactionDuringFetch).isFalse();
    }

    @Test
    void skipsTheCycleWhenThePreviousOneIsStillRunning() throws Exception{
        CountDownLatch fetching = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        FakeSource gios = new FakeSource("gios", SourceType.REFERENCE).behaving(() -> {
            fetching.countDown();
            awaitQuietly(release);
            return List.of(station("1", 50.0, 19.0));
        });
        IngestService service = service(gios);
        ExecutorService executor = Executors.newSingleThreadExecutor();

        try{
            Future<List<IngestResult>> running = executor.submit(service::ingestAll);
            assertThat(fetching.await(10, TimeUnit.SECONDS)).isTrue();

            assertThat(service.ingestAll()).isEmpty();
            assertThat(gios.fetchCount()).isEqualTo(1);

            release.countDown();
            assertThat(running.get(10, TimeUnit.SECONDS)).extracting(IngestResult::status)
                    .containsExactly(SUCCESS);
            assertThat(service.ingestAll()).hasSize(1);
            assertThat(gios.fetchCount()).isEqualTo(2);
        }finally{
            release.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void serviceFromTheContextWorksWithoutAnySource(){
        assertThat(contextService.ingestAll()).isEmpty();
        assertThat(context.getBeansOfType(ReadingFilter.class)).hasSize(1);
        assertThat(context.getBeansOfType(IngestScheduler.class)).isEmpty();
    }

    private IngestService service(FakeSource... sources){
        return new IngestService(List.of(sources), stationRepository, measurementRepository, filter, transactionManager, clock);
    }

    private static void awaitQuietly(CountDownLatch latch){
        try{
            latch.await(10, TimeUnit.SECONDS);
        }catch(InterruptedException e){
            Thread.currentThread()
                    .interrupt();
        }
    }

    private List<StoredStation> stations(){
        return jdbc.sql("SELECT * FROM station ORDER BY source_id, external_id")
                .query(StoredStation.class)
                .list();
    }

    private List<StoredMeasurement> measurements(){
        return jdbc.sql("""
                        SELECT s.external_id, m.parameter, m.value, m.unit, m.measured_at, m.fetched_at
                        FROM measurement m JOIN station s ON s.id = m.station_id
                        ORDER BY s.external_id, m.parameter, m.measured_at""")
                .query(StoredMeasurement.class)
                .list();
    }

    private record StoredStation(long id, String sourceId, String externalId, String name, double lat, double lon, String sourceType, int active){
    }

    private record StoredMeasurement(String externalId, String parameter, double value, String unit, long measuredAt, long fetchedAt){
    }
}
