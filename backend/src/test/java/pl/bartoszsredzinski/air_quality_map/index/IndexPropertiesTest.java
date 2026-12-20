package pl.bartoszsredzinski.air_quality_map.index;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import pl.bartoszsredzinski.air_quality_map.measurement.Parameter;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class IndexPropertiesTest{

    // Oficjalna tabela EAQI (ETC HE Report 2024/17, tabela 5.2), zapisana niezależnie od application.yaml.
    static final Map<Parameter, List<Double>> OFFICIAL = Map.of(
            Parameter.PM25, List.of(5.0, 15.0, 50.0, 90.0, 140.0),
            Parameter.PM10, List.of(15.0, 45.0, 120.0, 195.0, 270.0),
            Parameter.O3, List.of(60.0, 100.0, 120.0, 160.0, 180.0),
            Parameter.NO2, List.of(10.0, 25.0, 60.0, 100.0, 150.0),
            Parameter.SO2, List.of(20.0, 40.0, 125.0, 190.0, 275.0));

    private final ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(IndexConfig.class);

    /**
     * Właściwości z oficjalną tabelą; para (klucz, wartość) w {@code overrides} zastępuje wpis albo go usuwa, gdy
     * wartość to null. Klucze względem prefiksu {@code aqm.index}.
     */
    private static String[] properties(String... overrides){
        Map<String, String> values = new LinkedHashMap<>();
        OFFICIAL.forEach((parameter, limits) -> values.put("thresholds." + parameter.name(), limits.stream()
                .map(limit -> String.valueOf(limit.intValue()))
                .collect(Collectors.joining(","))));
        for(int i = 0; i < overrides.length; i += 2){
            if(overrides[i + 1] == null){
                values.remove(overrides[i]);
            }else{
                values.put(overrides[i], overrides[i + 1]);
            }
        }
        List<String> result = new ArrayList<>();
        values.forEach((key, value) -> result.add("aqm.index." + key + "=" + value));
        return result.toArray(String[]::new);
    }

    @Test
    void bindsTheOfficialTableWithTheDefaultReadingAge(){
        runner.withPropertyValues(properties())
                .run(context -> {
                    IndexProperties properties = context.getBean(IndexProperties.class);

                    assertThat(properties.thresholds()).isEqualTo(OFFICIAL);
                    assertThat(properties.maxReadingAge()).isEqualTo(Duration.ofHours(3));
                });
    }

    @Test
    void bindsOverriddenValues(){
        runner.withPropertyValues(properties("thresholds.PM10", "1,2,3,4,5", "max-reading-age", "90m"))
                .run(context -> {
                    IndexProperties properties = context.getBean(IndexProperties.class);

                    assertThat(properties.thresholds()).containsEntry(Parameter.PM10, List.of(1.0, 2.0, 3.0, 4.0, 5.0))
                            .containsEntry(Parameter.PM25, OFFICIAL.get(Parameter.PM25));
                    assertThat(properties.maxReadingAge()).isEqualTo(Duration.ofMinutes(90));
                });
    }

    @Test
    void acceptsLowerCaseParameterNames(){
        runner.withPropertyValues("aqm.index.thresholds.pm25=5,15,50,90,140", "aqm.index.thresholds.pm10=15,45,120,195,270", "aqm.index.thresholds.o3=60,100,120,160,180",
                        "aqm.index.thresholds.no2=10,25,60,100,150", "aqm.index.thresholds.so2=20,40,125,190,275")
                .run(context -> assertThat(context.getBean(IndexProperties.class)
                        .thresholds()).isEqualTo(OFFICIAL));
    }

    @Test
    void applicationYamlContainsTheOfficialTable(){
        runner.withInitializer(new ConfigDataApplicationContextInitializer())
                .run(context -> {
                    IndexProperties properties = context.getBean(IndexProperties.class);

                    assertThat(properties.thresholds()).isEqualTo(OFFICIAL);
                    assertThat(properties.maxReadingAge()).isEqualTo(Duration.ofHours(3));
                });
    }

    static Stream<Arguments> invalidConfigurations(){
        return Stream.of(
                Arguments.of("SO2 missing", new String[]{"thresholds.SO2", null}, "thresholds must define"),
                Arguments.of("no thresholds at all", new String[]{"thresholds.PM25", null, "thresholds.PM10", null, "thresholds.O3", null, "thresholds.NO2", null, "thresholds.SO2", null}, "thresholds must define"),
                Arguments.of("four limits", new String[]{"thresholds.PM25", "5,15,50,90"}, "thresholds must define"),
                Arguments.of("six limits", new String[]{"thresholds.PM25", "5,15,50,90,140,200"}, "thresholds must define"),
                Arguments.of("two equal limits", new String[]{"thresholds.PM25", "5,15,15,90,140"}, "thresholds must define"),
                Arguments.of("decreasing limits", new String[]{"thresholds.PM25", "5,15,50,40,140"}, "thresholds must define"),
                Arguments.of("zero limit", new String[]{"thresholds.PM25", "0,15,50,90,140"}, "thresholds must define"),
                Arguments.of("negative limit", new String[]{"thresholds.PM25", "-5,15,50,90,140"}, "thresholds must define"),
                Arguments.of("infinite limit", new String[]{"thresholds.PM25", "5,15,50,90,Infinity"}, "thresholds must define"),
                Arguments.of("zero reading age", new String[]{"max-reading-age", "0s"}, "maxReadingAge must be positive"),
                Arguments.of("negative reading age", new String[]{"max-reading-age", "-1h"}, "maxReadingAge must be positive"));
    }

    @ParameterizedTest(name = "{0} is rejected")
    @MethodSource("invalidConfigurations")
    void rejectsInvalidConfiguration(String description, String[] overrides, String expectedInMessage){
        runner.withPropertyValues(properties(overrides))
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure()).hasStackTraceContaining(expectedInMessage);
                });
    }

    @Test
    void thereIsOneLimitPerLevelExceptTheLast(){
        assertThat(IndexProperties.BAND_LIMITS).isEqualTo(5);
    }

    @Test
    void copiesItsInputAndExposesImmutableData(){
        Map<Parameter, List<Double>> input = new java.util.EnumMap<>(Parameter.class);
        List<Double> pm25 = new ArrayList<>(OFFICIAL.get(Parameter.PM25));
        input.put(Parameter.PM25, pm25);

        IndexProperties properties = new IndexProperties(input, Duration.ofHours(3));
        pm25.set(0, 999.0);
        input.put(Parameter.SO2, List.of(1.0));

        assertThat(properties.thresholds()).containsOnlyKeys(Parameter.PM25);
        assertThat(properties.thresholds()
                .get(Parameter.PM25)).startsWith(5.0);
        assertThatThrownBy(() -> properties.thresholds()
                .put(Parameter.NO2, List.of())).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> properties.thresholds()
                .get(Parameter.PM25)
                .add(1.0)).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void missingThresholdsAreAnEmptyInvalidTable(){
        IndexProperties properties = new IndexProperties(null, Duration.ofHours(3));

        assertThat(properties.thresholds()).isEmpty();
        assertThat(properties.isThresholdsValid()).isFalse();
    }
}
