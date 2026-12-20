package pl.bartoszsredzinski.air_quality_map.index;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import pl.bartoszsredzinski.air_quality_map.measurement.Parameter;

import java.time.Duration;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static pl.bartoszsredzinski.air_quality_map.index.EaqiLevel.EXTREMELY_POOR;
import static pl.bartoszsredzinski.air_quality_map.index.EaqiLevel.FAIR;
import static pl.bartoszsredzinski.air_quality_map.index.EaqiLevel.GOOD;
import static pl.bartoszsredzinski.air_quality_map.index.EaqiLevel.MODERATE;
import static pl.bartoszsredzinski.air_quality_map.index.EaqiLevel.POOR;
import static pl.bartoszsredzinski.air_quality_map.index.EaqiLevel.VERY_POOR;
import static pl.bartoszsredzinski.air_quality_map.index.IndexPropertiesTest.OFFICIAL;

class AirQualityIndexCalculatorTest{

    private final AirQualityIndexCalculator calculator = new AirQualityIndexCalculator(new IndexProperties(OFFICIAL, Duration.ofHours(3)));

    static Stream<Arguments> bands(){
        return OFFICIAL.entrySet()
                .stream()
                .flatMap(entry -> IntStream.range(0, 5)
                        .mapToObj(band -> Arguments.of(entry.getKey(), band, entry.getValue()
                                .get(band))));
    }

    // Granica należy do niższego pasma: 5,0 to jeszcze good, a tuż powyżej już fair.
    @ParameterizedTest(name = "{0}: {2} closes band {1}")
    @MethodSource("bands")
    void upperLimitBelongsToTheLowerBand(Parameter parameter, int band, double limit){
        assertThat(calculator.level(parameter, limit)).isEqualTo(EaqiLevel.values()[band]);
        assertThat(calculator.level(parameter, Math.nextUp(limit))).isEqualTo(EaqiLevel.values()[band + 1]);
    }

    // Raport EEA zapisuje pasma jako liczby całkowite (0-5, 6-15); ułamki porównujemy bez zaokrąglania.
    @Test
    void fractionalValuesAreNotRounded(){
        assertThat(calculator.level(Parameter.PM25, 4.9)).isEqualTo(GOOD);
        assertThat(calculator.level(Parameter.PM25, 5.4)).isEqualTo(FAIR);
        assertThat(calculator.level(Parameter.PM25, 15.1)).isEqualTo(MODERATE);
    }

    @Test
    void zeroAndNegativeValuesAreGood(){
        assertThat(calculator.level(Parameter.SO2, 0.0)).isEqualTo(GOOD);
        assertThat(calculator.level(Parameter.SO2, -3.0)).isEqualTo(GOOD);
    }

    @Test
    void everythingAboveTheLastLimitIsExtremelyPoor(){
        assertThat(calculator.level(Parameter.PM10, 270.1)).isEqualTo(EXTREMELY_POOR);
        assertThat(calculator.level(Parameter.O3, 1_000_000.0)).isEqualTo(EXTREMELY_POOR);
    }

    @Test
    void sameConcentrationIsAnotherLevelForAnotherParameter(){
        assertThat(calculator.level(Parameter.PM25, 60.0)).isEqualTo(POOR);
        assertThat(calculator.level(Parameter.PM10, 60.0)).isEqualTo(MODERATE);
        assertThat(calculator.level(Parameter.O3, 60.0)).isEqualTo(GOOD);
        assertThat(calculator.level(Parameter.NO2, 60.0)).isEqualTo(MODERATE);
        assertThat(calculator.level(Parameter.SO2, 60.0)).isEqualTo(MODERATE);
    }

    @ParameterizedTest(name = "{0} is rejected")
    @ValueSource(doubles = {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    void rejectsValuesThatAreNotFinite(double value){
        assertThatIllegalArgumentException().isThrownBy(() -> calculator.level(Parameter.PM10, value));
    }

    @Test
    void usesTheConfiguredThresholds(){
        Map<Parameter, List<Double>> custom = new EnumMap<>(OFFICIAL);
        custom.put(Parameter.PM25, List.of(1.0, 2.0, 3.0, 4.0, 5.0));
        AirQualityIndexCalculator strict = new AirQualityIndexCalculator(new IndexProperties(custom, Duration.ofHours(3)));

        assertThat(strict.level(Parameter.PM25, 2.5)).isEqualTo(MODERATE);
        assertThat(strict.level(Parameter.PM10, 2.5)).isEqualTo(GOOD);
    }

    @Test
    void overallIsTheWorstLevel(){
        Optional<EaqiLevel> overall = calculator.overall(Map.of(Parameter.PM25, 3.0, Parameter.NO2, 30.0, Parameter.O3, 130.0));

        assertThat(overall).contains(POOR);
    }

    @Test
    void overallOfASingleParameterIsItsLevel(){
        assertThat(calculator.overall(Map.of(Parameter.NO2, 1000.0))).contains(EXTREMELY_POOR);
        assertThat(calculator.overall(Map.of(Parameter.PM25, 0.0))).contains(GOOD);
    }

    @Test
    void overallDoesNotDependOnTheOrderOfParameters(){
        Map<Parameter, Double> concentrations = new EnumMap<>(Parameter.class);
        concentrations.put(Parameter.SO2, 130.0);
        concentrations.put(Parameter.PM25, 100.0);
        concentrations.put(Parameter.PM10, 10.0);

        assertThat(calculator.overall(concentrations)).contains(VERY_POOR);
    }

    @Test
    void overallOfNothingIsEmpty(){
        assertThat(calculator.overall(Map.of())).isEmpty();
    }

    static Stream<Arguments> parameterSets(){
        return Stream.of(
                Arguments.of(EnumSet.of(Parameter.PM25, Parameter.NO2), true),
                Arguments.of(EnumSet.of(Parameter.PM10, Parameter.NO2), true),
                Arguments.of(EnumSet.allOf(Parameter.class), true),
                Arguments.of(EnumSet.of(Parameter.PM25), false),
                Arguments.of(EnumSet.of(Parameter.PM10), false),
                Arguments.of(EnumSet.of(Parameter.NO2), false),
                Arguments.of(EnumSet.of(Parameter.PM25, Parameter.PM10), false),
                Arguments.of(EnumSet.of(Parameter.NO2, Parameter.O3, Parameter.SO2), false),
                Arguments.of(EnumSet.of(Parameter.PM25, Parameter.O3, Parameter.SO2), false),
                Arguments.of(EnumSet.noneOf(Parameter.class), false));
    }

    @ParameterizedTest(name = "{0} complete: {1}")
    @MethodSource("parameterSets")
    void completenessNeedsParticulatesAndNitrogenDioxide(Set<Parameter> parameters, boolean expected){
        assertThat(calculator.isComplete(parameters)).isEqualTo(expected);
    }
}
