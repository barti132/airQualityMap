package pl.bartoszsredzinski.air_quality_map.station;

import org.junit.jupiter.api.Test;
import pl.bartoszsredzinski.air_quality_map.index.AirQualityIndexCalculator;
import pl.bartoszsredzinski.air_quality_map.index.EaqiLevel;
import pl.bartoszsredzinski.air_quality_map.index.IndexProperties;
import pl.bartoszsredzinski.air_quality_map.measurement.Parameter;
import pl.bartoszsredzinski.air_quality_map.station.StationSnapshot.Reading;
import pl.bartoszsredzinski.air_quality_map.support.MutableClock;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StationServiceTest{

    // Oficjalna tabela EAQI (ETC HE Report 2024/17, tabela 5.2).
    private static final Map<Parameter, List<Double>> TABLE = Map.of(
            Parameter.PM25, List.of(5.0, 15.0, 50.0, 90.0, 140.0),
            Parameter.PM10, List.of(15.0, 45.0, 120.0, 195.0, 270.0),
            Parameter.O3, List.of(60.0, 100.0, 120.0, 160.0, 180.0),
            Parameter.NO2, List.of(10.0, 25.0, 60.0, 100.0, 150.0),
            Parameter.SO2, List.of(20.0, 40.0, 125.0, 190.0, 275.0));

    private static final Instant NOW = Instant.parse("2026-12-19T23:00:00Z");
    private static final Duration MAX_AGE = Duration.ofHours(3);
    private static final BoundingBox BOX = new BoundingBox(14.0, 49.0, 24.3, 55.0);

    private final MutableClock clock = new MutableClock(NOW);
    private final StationQueryRepository repository = mock(StationQueryRepository.class);

    private StationService service(Duration maxReadingAge){
        IndexProperties properties = new IndexProperties(TABLE, maxReadingAge);
        return new StationService(repository, new AirQualityIndexCalculator(properties), properties, clock);
    }

    private static Reading reading(Parameter parameter, double value, Instant measuredAt){
        return new Reading(parameter, value, "µg/m³", measuredAt);
    }

    private static StationSnapshot station(long id, Reading... readings){
        return new StationSnapshot(id, "gios", SourceType.REFERENCE, "Station " + id, 50.0 + id, 19.0 + id, List.of(readings));
    }

    private List<StationResponse> respondWith(StationSnapshot... stations){
        when(repository.findActiveInBounds(BOX, null)).thenReturn(List.of(stations));
        return service(MAX_AGE).findStations(BOX, null);
    }

    @Test
    void mapsTheStationDetails(){
        List<StationResponse> result = respondWith(new StationSnapshot(7, "sensor", SourceType.LOW_COST, "Citizen", 50.5, 19.5, List.of()));

        assertThat(result).singleElement()
                .satisfies(station -> {
                    assertThat(station.id()).isEqualTo(7);
                    assertThat(station.sourceId()).isEqualTo("sensor");
                    assertThat(station.sourceType()).isEqualTo(SourceType.LOW_COST);
                    assertThat(station.name()).isEqualTo("Citizen");
                    assertThat(station.lat()).isEqualTo(50.5);
                    assertThat(station.lon()).isEqualTo(19.5);
                });
    }

    @Test
    void computesTheLevelOfEachReadingAndTheWorstOneForTheStation(){
        Instant recent = NOW.minus(Duration.ofMinutes(30));

        List<StationResponse> result = respondWith(station(1, reading(Parameter.PM25, 3.0, recent), reading(Parameter.NO2, 30.0, recent), reading(Parameter.O3, 130.0, recent)));

        assertThat(result).singleElement()
                .satisfies(station -> {
                    assertThat(station.level()).isEqualTo(EaqiLevel.POOR);
                    assertThat(station.readings()).extracting(StationResponse.Reading::parameter, StationResponse.Reading::value, StationResponse.Reading::level)
                            .containsExactly(tuple(Parameter.PM25, 3.0, EaqiLevel.GOOD), tuple(Parameter.NO2, 30.0, EaqiLevel.MODERATE), tuple(Parameter.O3, 130.0, EaqiLevel.POOR));
                });
    }

    @Test
    void keepsUnitAndMeasurementTimeOfEachReading(){
        Instant recent = NOW.minus(Duration.ofMinutes(30));

        List<StationResponse> result = respondWith(station(1, reading(Parameter.PM10, 21.5, recent)));

        assertThat(result.getFirst()
                .readings()).containsExactly(new StationResponse.Reading(Parameter.PM10, 21.5, "µg/m³", recent, EaqiLevel.FAIR));
    }

    @Test
    void dropsReadingsOlderThanTheMaximumAgeAndIgnoresThemInTheLevel(){
        Instant stale = NOW.minus(MAX_AGE)
                .minusSeconds(1);
        Instant recent = NOW.minus(Duration.ofHours(1));

        List<StationResponse> result = respondWith(station(1, reading(Parameter.PM10, 500.0, stale), reading(Parameter.NO2, 30.0, recent)));

        assertThat(result).singleElement()
                .satisfies(station -> {
                    assertThat(station.readings()).extracting(StationResponse.Reading::parameter)
                            .containsExactly(Parameter.NO2);
                    assertThat(station.level()).isEqualTo(EaqiLevel.MODERATE);
                });
    }

    @Test
    void keepsAReadingExactlyAtTheMaximumAge(){
        List<StationResponse> result = respondWith(station(1, reading(Parameter.PM10, 21.5, NOW.minus(MAX_AGE))));

        assertThat(result.getFirst()
                .readings()).extracting(StationResponse.Reading::parameter)
                .containsExactly(Parameter.PM10);
    }

    @Test
    void stationWithOnlyStaleReadingsHasNoLevel(){
        Instant stale = NOW.minus(Duration.ofHours(5));

        List<StationResponse> result = respondWith(station(1, reading(Parameter.PM10, 21.5, stale), reading(Parameter.NO2, 5.0, stale)));

        assertThat(result).singleElement()
                .satisfies(station -> {
                    assertThat(station.level()).isNull();
                    assertThat(station.complete()).isFalse();
                    assertThat(station.readings()).isEmpty();
                });
    }

    @Test
    void stationWithoutReadingsHasNoLevel(){
        List<StationResponse> result = respondWith(station(1));

        assertThat(result).singleElement()
                .satisfies(station -> {
                    assertThat(station.level()).isNull();
                    assertThat(station.complete()).isFalse();
                    assertThat(station.readings()).isEmpty();
                });
    }

    @Test
    void completeNeedsParticulatesAndNitrogenDioxideAmongTheFreshReadings(){
        Instant recent = NOW.minus(Duration.ofMinutes(30));

        List<StationResponse> result = respondWith(station(1, reading(Parameter.PM10, 20.0, recent), reading(Parameter.NO2, 20.0, recent)), station(2, reading(Parameter.PM25, 4.0, recent)),
                station(3, reading(Parameter.PM25, 4.0, recent), reading(Parameter.NO2, 5.0, NOW.minus(Duration.ofHours(6)))));

        assertThat(result).extracting(StationResponse::id, StationResponse::complete)
                .containsExactly(tuple(1L, true), tuple(2L, false), tuple(3L, false));
    }

    @Test
    void usesTheClockToDecideWhatIsFresh(){
        Instant measuredAt = NOW.minus(Duration.ofHours(2));
        when(repository.findActiveInBounds(BOX, null)).thenReturn(List.of(station(1, reading(Parameter.PM10, 21.5, measuredAt))));
        StationService service = service(MAX_AGE);

        assertThat(service.findStations(BOX, null)
                .getFirst()
                .readings()).hasSize(1);

        clock.advance(Duration.ofHours(2));

        assertThat(service.findStations(BOX, null)
                .getFirst()
                .readings()).isEmpty();
    }

    @Test
    void usesTheConfiguredMaximumAge(){
        when(repository.findActiveInBounds(BOX, null)).thenReturn(List.of(station(1, reading(Parameter.PM10, 21.5, NOW.minus(Duration.ofHours(1))))));

        assertThat(service(Duration.ofMinutes(30)).findStations(BOX, null)
                .getFirst()
                .readings()).isEmpty();
        assertThat(service(Duration.ofHours(2)).findStations(BOX, null)
                .getFirst()
                .readings()).hasSize(1);
    }

    @Test
    void passesTheBoundsAndTheSourceToTheRepository(){
        when(repository.findActiveInBounds(BOX, "gios")).thenReturn(List.of());

        assertThat(service(MAX_AGE).findStations(BOX, "gios")).isEmpty();

        verify(repository).findActiveInBounds(BOX, "gios");
    }

    @Test
    void keepsTheOrderOfStationsFromTheRepository(){
        List<StationResponse> result = respondWith(station(3), station(1), station(2));

        assertThat(result).extracting(StationResponse::id)
                .containsExactly(3L, 1L, 2L);
    }
}
