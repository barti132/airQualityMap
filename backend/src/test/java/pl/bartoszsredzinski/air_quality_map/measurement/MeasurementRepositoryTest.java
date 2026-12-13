package pl.bartoszsredzinski.air_quality_map.measurement;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import pl.bartoszsredzinski.air_quality_map.support.SqliteIntegrationTest;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MeasurementRepositoryTest extends SqliteIntegrationTest{

    private static final Instant TEN = Instant.parse("2026-01-02T10:00:00Z");
    private static final Instant ELEVEN = Instant.parse("2026-01-02T11:00:00Z");
    private static final Instant NOON = Instant.parse("2026-01-02T12:00:00Z");

    @Autowired
    private MeasurementRepository repository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private long stationId;

    @BeforeEach
    void createStation(){
        stationId = insertStation("1");
    }

    @Test
    void storesEveryColumnWithTimesAsEpochSeconds(){
        int written = repository.upsertAll(List.of(
                new MeasurementRow(stationId, Parameter.PM10, 21.5, "µg/m³", TEN.plusMillis(900), ELEVEN)));

        assertThat(written).isEqualTo(1);
        assertThat(measurements()).singleElement()
                .usingRecursiveComparison()
                .ignoringFields("id")
                .isEqualTo(new StoredMeasurement(0, stationId, "PM10", 21.5, "µg/m³",
                        TEN.getEpochSecond(), ELEVEN.getEpochSecond()));
    }

    @Test
    void storesEveryParameterByName(){
        List<MeasurementRow> rows = Arrays.stream(Parameter.values())
                .map(parameter -> new MeasurementRow(stationId, parameter, 1.0, "µg/m³", TEN, ELEVEN))
                .toList();

        assertThat(repository.upsertAll(rows)).isEqualTo(Parameter.values().length);
        assertThat(measurements()).extracting(StoredMeasurement::parameter)
                .containsExactlyInAnyOrder("PM25", "PM10", "NO2", "O3", "SO2");
    }

    @Test
    void updatesValueUnitAndFetchTimeOfTheSameMeasurement(){
        repository.upsertAll(List.of(new MeasurementRow(stationId, Parameter.PM10, 10.0, "old", TEN, ELEVEN)));
        long id = measurements().getFirst().id();

        int written = repository.upsertAll(List.of(new MeasurementRow(stationId, Parameter.PM10, 20.0, "µg/m³", TEN, NOON)));

        assertThat(written).isEqualTo(1);
        assertThat(measurements()).containsExactly(new StoredMeasurement(id, stationId, "PM10", 20.0, "µg/m³",
                TEN.getEpochSecond(), NOON.getEpochSecond()));
    }

    @Test
    void keepsMeasurementsThatDifferInStationParameterOrTime(){
        long otherStation = insertStation("2");

        repository.upsertAll(List.of(
                new MeasurementRow(stationId, Parameter.PM10, 1.0, "µg/m³", TEN, NOON),
                new MeasurementRow(otherStation, Parameter.PM10, 2.0, "µg/m³", TEN, NOON),
                new MeasurementRow(stationId, Parameter.PM25, 3.0, "µg/m³", TEN, NOON),
                new MeasurementRow(stationId, Parameter.PM10, 4.0, "µg/m³", ELEVEN, NOON)));

        assertThat(measurements()).extracting(StoredMeasurement::value)
                .containsExactlyInAnyOrder(1.0, 2.0, 3.0, 4.0);
    }

    @Test
    void lastRowWinsWhenOneBatchRepeatsTheKey(){
        repository.upsertAll(List.of(
                new MeasurementRow(stationId, Parameter.PM10, 10.0, "µg/m³", TEN, NOON),
                new MeasurementRow(stationId, Parameter.PM10, 30.0, "µg/m³", TEN, NOON)));

        assertThat(measurements()).extracting(StoredMeasurement::value).containsExactly(30.0);
    }

    @Test
    void emptyListWritesNothing(){
        assertThat(repository.upsertAll(List.of())).isZero();
        assertThat(measurements()).isEmpty();
    }

    @Test
    void failsOnUnknownStation(){
        assertThatThrownBy(() -> repository.upsertAll(List.of(
                new MeasurementRow(999_999L, Parameter.PM10, 1.0, "µg/m³", TEN, NOON))))
                .rootCause()
                .hasMessageContaining("FOREIGN KEY constraint failed");
    }

    @Test
    void writesThousandRowsInTheTransactionOfTheCaller(){
        Integer written = new TransactionTemplate(transactionManager)
                .execute(status -> repository.upsertAll(hourlyRows(1000)));

        assertThat(written).isEqualTo(1000);
        assertThat(measurements()).hasSize(1000);
    }

    @Test
    void rollsBackTogetherWithTheTransactionOfTheCaller(){
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            repository.upsertAll(hourlyRows(10));
            status.setRollbackOnly();
        });

        assertThat(measurements()).isEmpty();
    }

    @Test
    void oneBadRowLeavesNothingBehindInATransaction(){
        List<MeasurementRow> rows = List.of(
                new MeasurementRow(stationId, Parameter.PM10, 1.0, "µg/m³", TEN, NOON),
                new MeasurementRow(999_999L, Parameter.PM10, 2.0, "µg/m³", TEN, NOON),
                new MeasurementRow(stationId, Parameter.PM25, 3.0, "µg/m³", TEN, NOON));

        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> repository.upsertAll(rows)))
                .rootCause()
                .hasMessageContaining("FOREIGN KEY constraint failed");
        assertThat(measurements()).isEmpty();
    }

    private List<MeasurementRow> hourlyRows(int count){
        return IntStream.range(0, count)
                .mapToObj(hour -> new MeasurementRow(stationId, Parameter.PM10, hour, "µg/m³",
                        TEN.plusSeconds(3600L * hour), NOON))
                .toList();
    }

    // Raw SQL keeps these tests independent from StationRepository.
    private long insertStation(String externalId){
        return jdbc.sql("""
                        INSERT INTO station (source_id, external_id, name, lat, lon, source_type)
                        VALUES ('gios', ?, 'Test station', 50.0, 19.0, 'REFERENCE')
                        RETURNING id""")
                .param(externalId)
                .query(Long.class)
                .single();
    }

    private List<StoredMeasurement> measurements(){
        return jdbc.sql("SELECT * FROM measurement ORDER BY id")
                .query(StoredMeasurement.class)
                .list();
    }

    private record StoredMeasurement(long id, long stationId, String parameter, double value, String unit,
                                     long measuredAt, long fetchedAt){
    }
}
