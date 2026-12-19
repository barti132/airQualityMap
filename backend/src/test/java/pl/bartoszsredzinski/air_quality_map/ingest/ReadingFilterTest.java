package pl.bartoszsredzinski.air_quality_map.ingest;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import pl.bartoszsredzinski.air_quality_map.measurement.Parameter;
import pl.bartoszsredzinski.air_quality_map.source.ParameterReading;
import pl.bartoszsredzinski.air_quality_map.source.StationReading;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static pl.bartoszsredzinski.air_quality_map.ingest.FakeSource.reading;
import static pl.bartoszsredzinski.air_quality_map.ingest.FakeSource.station;

class ReadingFilterTest{

    private static final Instant TEN = Instant.parse("2026-01-02T10:00:00Z");

    // Obszar 49-55 N, 14-25 E, próg PM10 obniżony do 100; pozostałe progi domyślne (PM25 1000).
    private final ReadingFilter filter = new ReadingFilter(new IngestProperties(new IngestProperties.Bounds(49.0, 55.0, 14.0, 25.0), Map.of(Parameter.PM10, 100.0)));

    @Test
    void keepsStationInsideTheAreaUnchanged(){
        StationReading station = station("1", 52.0, 20.0, reading(Parameter.PM10, 20.0, TEN), reading(Parameter.NO2, 10.0, TEN));

        FilterResult result = filter.apply(List.of(station));

        assertThat(result.stations()).containsExactly(station);
        assertThat(result.rejectedStations()).isZero();
        assertThat(result.rejectedReadings()).isZero();
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({"below the southern edge, 48.99, 20.0", "above the northern edge, 55.01, 20.0", "before the western edge, 52.0, 13.99", "beyond the eastern edge, 52.0, 25.01"})
    void rejectsStationOutsideTheAreaTogetherWithItsReadings(String description, double lat, double lon){
        StationReading outside = station("1", lat, lon, reading(Parameter.PM10, 20.0, TEN));

        FilterResult result = filter.apply(List.of(outside));

        assertThat(result.stations()).isEmpty();
        assertThat(result.rejectedStations()).isEqualTo(1);
        assertThat(result.rejectedReadings()).isZero();
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({"south-west corner, 49.0, 14.0", "north-east corner, 55.0, 25.0", "south-east corner, 49.0, 25.0", "north-west corner, 55.0, 14.0"})
    void keepsStationOnTheEdgeOfTheArea(String description, double lat, double lon){
        FilterResult result = filter.apply(List.of(station("1", lat, lon)));

        assertThat(result.stations()).hasSize(1);
        assertThat(result.rejectedStations()).isZero();
    }

    @Test
    void rejectsNegativeReadingButKeepsZero(){
        FilterResult result = filter.apply(List.of(station("1", 52.0, 20.0, reading(Parameter.PM25, -0.1, TEN), reading(Parameter.NO2, 0.0, TEN))));

        assertThat(readingsOf(result)).extracting(ParameterReading::parameter, ParameterReading::value)
                .containsExactly(tuple(Parameter.NO2, 0.0));
        assertThat(result.rejectedReadings()).isEqualTo(1);
    }

    @Test
    void keepsReadingEqualToTheLimitAndRejectsAnythingAbove(){
        FilterResult result = filter.apply(List.of(station("1", 52.0, 20.0, reading(Parameter.PM10, 100.0, TEN), reading(Parameter.PM10, Math.nextUp(100.0), TEN.plusSeconds(3600)))));

        assertThat(readingsOf(result)).extracting(ParameterReading::value)
                .containsExactly(100.0);
        assertThat(result.rejectedReadings()).isEqualTo(1);
    }

    @Test
    void appliesTheLimitOfEachParameterSeparately(){
        FilterResult result = filter.apply(List.of(station("1", 52.0, 20.0, reading(Parameter.PM10, 150.0, TEN), reading(Parameter.PM25, 150.0, TEN))));

        assertThat(readingsOf(result)).extracting(ParameterReading::parameter)
                .containsExactly(Parameter.PM25);
    }

    @Test
    void keepsStationWhoseReadingsWereAllRejected(){
        FilterResult result = filter.apply(List.of(station("1", 52.0, 20.0, reading(Parameter.PM10, -1.0, TEN), reading(Parameter.PM10, 500.0, TEN.plusSeconds(3600)))));

        assertThat(result.stations()).singleElement()
                .satisfies(station -> {
                    assertThat(station.externalId()).isEqualTo("1");
                    assertThat(station.readings()).isEmpty();
                });
        assertThat(result.rejectedReadings()).isEqualTo(2);
    }

    @Test
    void keepsStationDetailsWhenFilteringItsReadings(){
        FilterResult result = filter.apply(List.of(station("7", 51.5, 19.5, reading(Parameter.NO2, -5.0, TEN), reading(Parameter.O3, 30.0, TEN))));

        assertThat(result.stations()).singleElement()
                .satisfies(station -> {
                    assertThat(station.externalId()).isEqualTo("7");
                    assertThat(station.name()).isEqualTo("Station 7");
                    assertThat(station.lat()).isEqualTo(51.5);
                    assertThat(station.lon()).isEqualTo(19.5);
                });
    }

    @Test
    void countsRejectionsAcrossStationsAndKeepsTheirOrder(){
        FilterResult result = filter.apply(List.of(station("1", 52.0, 20.0, reading(Parameter.PM25, -1.0, TEN)), station("2", 60.0, 20.0, reading(Parameter.PM25, 5.0, TEN)),
                station("3", 52.0, 20.0, reading(Parameter.PM25, 5.0, TEN), reading(Parameter.PM10, 1000.0, TEN)), station("4", 10.0, 10.0)));

        assertThat(result.stations()).extracting(StationReading::externalId)
                .containsExactly("1", "3");
        assertThat(result.rejectedStations()).isEqualTo(2);
        assertThat(result.rejectedReadings()).isEqualTo(2);
    }

    @Test
    void emptyInputGivesEmptyResult(){
        FilterResult result = filter.apply(List.of());

        assertThat(result.stations()).isEmpty();
        assertThat(result.rejectedStations()).isZero();
        assertThat(result.rejectedReadings()).isZero();
    }

    private static List<ParameterReading> readingsOf(FilterResult result){
        assertThat(result.stations()).hasSize(1);
        return result.stations()
                .getFirst()
                .readings();
    }
}
