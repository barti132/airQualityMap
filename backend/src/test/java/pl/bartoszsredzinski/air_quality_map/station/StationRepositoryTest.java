package pl.bartoszsredzinski.air_quality_map.station;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import pl.bartoszsredzinski.air_quality_map.support.SqliteIntegrationTest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

class StationRepositoryTest extends SqliteIntegrationTest{

    @Autowired
    private StationRepository repository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    void insertsActiveStationWithEveryColumn(){
        long id = repository.upsert("gios", "11", "Kraków", 50.06, 19.94, SourceType.REFERENCE);

        assertThat(stations()).containsExactly(new StoredStation(id, "gios", "11", "Kraków", 50.06, 19.94, "REFERENCE", 1));
    }

    @ParameterizedTest
    @EnumSource(SourceType.class)
    void storesEverySourceType(SourceType sourceType){
        repository.upsert("any", "1", "Station", 50.0, 19.0, sourceType);

        assertThat(stations()).extracting(StoredStation::sourceType).containsExactly(sourceType.name());
    }

    @Test
    void returnsIdOfTheExistingStationWhenUpsertedAgain(){
        long first = repository.upsert("gios", "1", "First", 50.0, 19.0, SourceType.REFERENCE);
        long other = repository.upsert("gios", "2", "Second", 51.0, 20.0, SourceType.REFERENCE);

        long again = repository.upsert("gios", "1", "First", 50.0, 19.0, SourceType.REFERENCE);

        assertThat(again).isEqualTo(first).isNotEqualTo(other);
        assertThat(stations()).hasSize(2);
    }

    @Test
    void updatesDetailsOfTheExistingStation(){
        long id = repository.upsert("gios", "1", "Old name", 50.0, 19.0, SourceType.REFERENCE);

        repository.upsert("gios", "1", "New name", 52.23, 21.01, SourceType.LOW_COST);

        assertThat(stations()).containsExactly(new StoredStation(id, "gios", "1", "New name", 52.23, 21.01, "LOW_COST", 1));
    }

    @Test
    void reactivatesStationThatAppearsAgain(){
        repository.upsert("gios", "1", "Station", 50.0, 19.0, SourceType.REFERENCE);
        repository.deactivateAll("gios");

        repository.upsert("gios", "1", "Station", 50.0, 19.0, SourceType.REFERENCE);

        assertThat(stations()).extracting(StoredStation::active).containsExactly(1);
    }

    @Test
    void treatsTheSameExternalIdOfAnotherSourceAsAnotherStation(){
        long gios = repository.upsert("gios", "1", "Official", 50.0, 19.0, SourceType.REFERENCE);
        long sensor = repository.upsert("sensor", "1", "Citizen", 50.0, 19.0, SourceType.LOW_COST);

        assertThat(sensor).isNotEqualTo(gios);
        assertThat(stations()).hasSize(2);
    }

    @Test
    void deactivatesOnlyStationsOfTheGivenSourceAndKeepsTheRows(){
        repository.upsert("gios", "1", "A", 50.0, 19.0, SourceType.REFERENCE);
        repository.upsert("gios", "2", "B", 51.0, 20.0, SourceType.REFERENCE);
        repository.upsert("sensor", "1", "C", 52.0, 21.0, SourceType.LOW_COST);

        int deactivated = repository.deactivateAll("gios");

        assertThat(deactivated).isEqualTo(2);
        assertThat(stations()).extracting(StoredStation::name, StoredStation::active)
                .containsExactly(tuple("A", 0),
                        tuple("B", 0),
                        tuple("C", 1));
    }

    @Test
    void deactivatingUnknownSourceChangesNothing(){
        repository.upsert("gios", "1", "A", 50.0, 19.0, SourceType.REFERENCE);

        assertThat(repository.deactivateAll("unknown")).isZero();
        assertThat(stations()).extracting(StoredStation::active).containsExactly(1);
    }

    @Test
    void joinsTheTransactionOfTheCaller(){
        repository.upsert("gios", "1", "A", 50.0, 19.0, SourceType.REFERENCE);

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            repository.deactivateAll("gios");
            repository.upsert("gios", "2", "B", 51.0, 20.0, SourceType.REFERENCE);
            status.setRollbackOnly();
        });

        assertThat(stations()).extracting(StoredStation::name, StoredStation::active)
                .containsExactly(tuple("A", 1));
    }

    @Test
    void failsOnCoordinatesRejectedByTheSchema(){
        assertThatThrownBy(() -> repository.upsert("gios", "1", "Broken", 100.0, 19.0, SourceType.REFERENCE))
                .rootCause()
                .hasMessageContaining("CHECK constraint failed");
        assertThat(stations()).isEmpty();
    }

    private List<StoredStation> stations(){
        return jdbc.sql("SELECT * FROM station ORDER BY source_id, external_id")
                .query(StoredStation.class)
                .list();
    }

    private record StoredStation(long id, String sourceId, String externalId, String name, double lat, double lon,
                                 String sourceType, int active){
    }
}
