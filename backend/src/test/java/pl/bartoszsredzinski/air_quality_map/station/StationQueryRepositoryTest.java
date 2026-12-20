package pl.bartoszsredzinski.air_quality_map.station;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import pl.bartoszsredzinski.air_quality_map.measurement.MeasurementRepository;
import pl.bartoszsredzinski.air_quality_map.measurement.MeasurementRow;
import pl.bartoszsredzinski.air_quality_map.measurement.Parameter;
import pl.bartoszsredzinski.air_quality_map.station.StationSnapshot.Reading;
import pl.bartoszsredzinski.air_quality_map.support.SqliteIntegrationTest;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

class StationQueryRepositoryTest extends SqliteIntegrationTest{

    // Prostokąt 19-20 E, 50-51 N: długość 19-20, szerokość 50-51 (różne zakresy wykrywają pomylone osie).
    private static final BoundingBox BOX = new BoundingBox(19.0, 50.0, 20.0, 51.0);
    private static final Instant T10 = Instant.parse("2026-01-02T10:00:00Z");
    private static final Instant T11 = Instant.parse("2026-01-02T11:00:00Z");
    private static final Instant T12 = Instant.parse("2026-01-02T12:00:00Z");
    private static final String UNIT = "µg/m³";

    @Autowired
    private StationQueryRepository repository;

    @Autowired
    private StationRepository stations;

    @Autowired
    private MeasurementRepository measurements;

    @Test
    void returnsTheStationsInsideTheBoxWithTheirDetails(){
        long inside = stations.upsert("gios", "1", "Kraków", 50.5, 19.5, SourceType.REFERENCE);
        stations.upsert("gios", "2", "Warszawa", 52.23, 21.01, SourceType.REFERENCE);

        List<StationSnapshot> result = repository.findActiveInBounds(BOX, null);

        assertThat(result).containsExactly(new StationSnapshot(inside, "gios", SourceType.REFERENCE, "Kraków", 50.5, 19.5, List.of()));
    }

    // Narożniki należą do obszaru, a punkt tuż za brzegiem już nie.
    @Test
    void edgesOfTheBoxAreInclusive(){
        stations.upsert("gios", "sw", "SW corner", 50.0, 19.0, SourceType.REFERENCE);
        stations.upsert("gios", "ne", "NE corner", 51.0, 20.0, SourceType.REFERENCE);
        stations.upsert("gios", "se", "SE corner", 50.0, 20.0, SourceType.REFERENCE);
        stations.upsert("gios", "nw", "NW corner", 51.0, 19.0, SourceType.REFERENCE);
        stations.upsert("gios", "south", "just south", Math.nextDown(50.0), 19.5, SourceType.REFERENCE);
        stations.upsert("gios", "north", "just north", Math.nextUp(51.0), 19.5, SourceType.REFERENCE);
        stations.upsert("gios", "west", "just west", 50.5, Math.nextDown(19.0), SourceType.REFERENCE);
        stations.upsert("gios", "east", "just east", 50.5, Math.nextUp(20.0), SourceType.REFERENCE);

        assertThat(repository.findActiveInBounds(BOX, null)).extracting(StationSnapshot::name)
                .containsExactly("SW corner", "NE corner", "SE corner", "NW corner");
    }

    @Test
    void excludesInactiveStations(){
        stations.upsert("gios", "active", "Active", 50.5, 19.5, SourceType.REFERENCE);
        long inactive = stations.upsert("gios", "inactive", "Inactive", 50.6, 19.6, SourceType.REFERENCE);
        jdbc.sql("UPDATE station SET active = 0 WHERE id = ?")
                .param(inactive)
                .update();

        assertThat(repository.findActiveInBounds(BOX, null)).extracting(StationSnapshot::name)
                .containsExactly("Active");
    }

    @Test
    void filtersBySourceOrReturnsAllSourcesForNull(){
        stations.upsert("gios", "g1", "Official", 50.2, 19.2, SourceType.REFERENCE);
        stations.upsert("sensor", "s1", "Citizen", 50.3, 19.3, SourceType.LOW_COST);

        assertThat(repository.findActiveInBounds(BOX, "gios")).extracting(StationSnapshot::name, StationSnapshot::sourceType)
                .containsExactly(tuple("Official", SourceType.REFERENCE));
        assertThat(repository.findActiveInBounds(BOX, "sensor")).extracting(StationSnapshot::name, StationSnapshot::sourceType)
                .containsExactly(tuple("Citizen", SourceType.LOW_COST));
        assertThat(repository.findActiveInBounds(BOX, null)).extracting(StationSnapshot::name)
                .containsExactly("Official", "Citizen");
        assertThat(repository.findActiveInBounds(BOX, "unknown")).isEmpty();
    }

    @Test
    void returnsNothingWhenThereAreNoStationsInTheBox(){
        stations.upsert("gios", "1", "Far away", 10.0, 10.0, SourceType.REFERENCE);

        assertThat(repository.findActiveInBounds(BOX, null)).isEmpty();
    }

    @Test
    void keepsAStationWithoutReadingsWithAnEmptyList(){
        long withReadings = stations.upsert("gios", "1", "With readings", 50.1, 19.1, SourceType.REFERENCE);
        stations.upsert("gios", "2", "Without readings", 50.2, 19.2, SourceType.REFERENCE);
        reading(withReadings, Parameter.PM10, 10.0, T10);

        assertThat(repository.findActiveInBounds(BOX, null)).extracting(StationSnapshot::name, snapshot -> snapshot.readings()
                        .size())
                .containsExactly(tuple("With readings", 1), tuple("Without readings", 0));
    }

    @Test
    void returnsTheNewestReadingOfEachParameterSeparately(){
        long station = stations.upsert("gios", "1", "Kraków", 50.5, 19.5, SourceType.REFERENCE);
        reading(station, Parameter.PM10, 20.0, T12);
        reading(station, Parameter.PM10, 10.0, T10);
        reading(station, Parameter.PM10, 15.0, T11);
        // starszy niż najnowszy pomiar PM10, ale to jedyny pomiar NO2, więc nie znika
        reading(station, Parameter.NO2, 5.0, T10);

        assertThat(repository.findActiveInBounds(BOX, null)).singleElement()
                .satisfies(snapshot -> assertThat(snapshot.readings()).containsExactly(new Reading(Parameter.PM10, 20.0, UNIT, T12), new Reading(Parameter.NO2, 5.0, UNIT, T10)));
    }

    @Test
    void ordersReadingsLikeTheParameterEnum(){
        long station = stations.upsert("gios", "1", "Kraków", 50.5, 19.5, SourceType.REFERENCE);
        reading(station, Parameter.SO2, 1.0, T10);
        reading(station, Parameter.O3, 2.0, T10);
        reading(station, Parameter.NO2, 3.0, T10);
        reading(station, Parameter.PM10, 4.0, T10);
        reading(station, Parameter.PM25, 5.0, T10);

        assertThat(repository.findActiveInBounds(BOX, null)).singleElement()
                .satisfies(snapshot -> assertThat(snapshot.readings()).extracting(Reading::parameter)
                        .containsExactly(Parameter.PM25, Parameter.PM10, Parameter.NO2, Parameter.O3, Parameter.SO2));
    }

    @Test
    void doesNotMixReadingsOfDifferentStations(){
        long first = stations.upsert("gios", "1", "First", 50.1, 19.1, SourceType.REFERENCE);
        long second = stations.upsert("gios", "2", "Second", 50.2, 19.2, SourceType.REFERENCE);
        reading(first, Parameter.PM10, 1.0, T12);
        reading(second, Parameter.PM10, 2.0, T10);

        assertThat(repository.findActiveInBounds(BOX, null)).extracting(StationSnapshot::name, snapshot -> snapshot.readings())
                .containsExactly(tuple("First", List.of(new Reading(Parameter.PM10, 1.0, UNIT, T12))), tuple("Second", List.of(new Reading(Parameter.PM10, 2.0, UNIT, T10))));
    }

    // Wiek pomiaru to sprawa serwisu (max-reading-age), repozytorium zwraca ostatni pomiar bez względu na wiek.
    @Test
    void returnsTheLatestReadingNoMatterHowOldItIs(){
        long station = stations.upsert("gios", "1", "Kraków", 50.5, 19.5, SourceType.REFERENCE);
        Instant longAgo = Instant.ofEpochSecond(1000);
        reading(station, Parameter.PM10, 7.0, longAgo);

        assertThat(repository.findActiveInBounds(BOX, null)).singleElement()
                .satisfies(snapshot -> assertThat(snapshot.readings()).containsExactly(new Reading(Parameter.PM10, 7.0, UNIT, longAgo)));
    }

    // Kolejność po id, a nie po szerokości geograficznej, po której skanuje indeks.
    @Test
    void ordersStationsById(){
        stations.upsert("gios", "a", "first by id", 50.9, 19.5, SourceType.REFERENCE);
        stations.upsert("gios", "b", "second by id", 50.5, 19.5, SourceType.REFERENCE);
        stations.upsert("gios", "c", "third by id", 50.1, 19.5, SourceType.REFERENCE);

        assertThat(repository.findActiveInBounds(BOX, null)).extracting(StationSnapshot::name)
                .containsExactly("first by id", "second by id", "third by id");
    }

    // Wydajność: ostatni pomiar pary ma być odczytem po indeksie, a nie skanem wszystkich pomiarów.
    @Test
    void queryPlanUsesBothIndexesAndNeverScansMeasurements(){
        List<String> plan = jdbc.sql("EXPLAIN QUERY PLAN " + StationQueryRepository.FIND_ACTIVE_IN_BOUNDS)
                .param("minLat", 50.0)
                .param("maxLat", 51.0)
                .param("minLon", 19.0)
                .param("maxLon", 20.0)
                .param("sourceId", null)
                .query((rs, rowNum) -> rs.getString("detail"))
                .list();

        assertThat(plan).anyMatch(detail -> detail.contains("idx_station_lat_lon"))
                .anyMatch(detail -> detail.contains("sqlite_autoindex_measurement_1"))
                .noneMatch(detail -> detail.startsWith("SCAN m"));
    }

    private void reading(long stationId, Parameter parameter, double value, Instant measuredAt){
        measurements.upsertAll(List.of(new MeasurementRow(stationId, parameter, value, UNIT, measuredAt, measuredAt)));
    }
}
