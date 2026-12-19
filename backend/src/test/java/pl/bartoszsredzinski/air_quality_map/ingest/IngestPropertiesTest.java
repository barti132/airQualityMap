package pl.bartoszsredzinski.air_quality_map.ingest;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import pl.bartoszsredzinski.air_quality_map.measurement.Parameter;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class IngestPropertiesTest{

    private final ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(PropertiesConfig.class);

    @EnableConfigurationProperties(IngestProperties.class)
    static class PropertiesConfig{
    }

    @Test
    void hasSensibleDefaults(){
        runner.run(context -> {
            IngestProperties properties = context.getBean(IngestProperties.class);

            assertThat(properties.bounds()).isEqualTo(new IngestProperties.Bounds(48.9, 55.0, 14.0, 24.3));
            assertThat(properties.maxValues()).containsExactlyInAnyOrderEntriesOf(
                    Map.of(Parameter.PM25, 1000.0, Parameter.PM10, 2000.0, Parameter.NO2, 1000.0, Parameter.O3, 1000.0, Parameter.SO2, 2000.0));
        });
    }

    @Test
    void defaultLimitsExistForEveryParameter(){
        runner.run(context -> assertThat(context.getBean(IngestProperties.class)
                .maxValues()
                .keySet()).containsExactlyInAnyOrder(Parameter.values()));
    }

    @ParameterizedTest(name = "{0} is inside the default area")
    @CsvSource({"Warszawa, 52.23, 21.01", "Gdańsk, 54.35, 18.65", "Szczecin, 53.43, 14.55", "Zgorzelec, 51.15, 15.0", "Przemyśl, 49.78, 22.77", "Suwałki, 54.10, 22.93"})
    void defaultAreaContainsPolishCities(String city, double lat, double lon){
        runner.run(context -> assertThat(context.getBean(IngestProperties.class)
                .bounds()
                .contains(lat, lon)).isTrue());
    }

    @ParameterizedTest(name = "{0} is outside the default area")
    @CsvSource({"Berlin, 52.52, 13.40", "Vilnius, 54.69, 25.28", "Copenhagen, 55.68, 12.57", "Vienna, 48.21, 16.37"})
    void defaultAreaExcludesForeignCapitals(String city, double lat, double lon){
        runner.run(context -> assertThat(context.getBean(IngestProperties.class)
                .bounds()
                .contains(lat, lon)).isFalse());
    }

    @Test
    void bindsOverriddenValuesAndKeepsDefaultsOfTheOthers(){
        runner.withPropertyValues("aqm.ingest.bounds.min-lat=50", "aqm.ingest.bounds.max-lon=23.5", "aqm.ingest.max-values.pm10=500", "aqm.ingest.max-values.O3=300")
                .run(context -> {
                    IngestProperties properties = context.getBean(IngestProperties.class);

                    assertThat(properties.bounds()).isEqualTo(new IngestProperties.Bounds(50.0, 55.0, 14.0, 23.5));
                    assertThat(properties.maxValues()).containsEntry(Parameter.PM10, 500.0)
                            .containsEntry(Parameter.O3, 300.0)
                            .containsEntry(Parameter.PM25, 1000.0)
                            .containsEntry(Parameter.NO2, 1000.0)
                            .containsEntry(Parameter.SO2, 2000.0);
                });
    }

    @ParameterizedTest(name = "{0}={1} is rejected")
    @CsvSource({"bounds.min-lat, 56, must be below", "bounds.max-lat, 40, must be below", "bounds.min-lon, 30, must be below", "bounds.max-lon, 10, must be below", "bounds.max-lat, 95, maxLat", "bounds.min-lat, -91, minLat", "bounds.max-lon, 181, maxLon", "bounds.min-lon, -181, minLon", "bounds.min-lat, 55, must be below", "bounds.min-lon, 24.3, must be below", "max-values.pm10, 0, must be positive", "max-values.no2, -5, must be positive", "max-values.so2, Infinity, must be positive"})
    void rejectsInvalidValues(String property, String value, String expectedInMessage){
        runner.withPropertyValues("aqm.ingest." + property + "=" + value)
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure()).hasStackTraceContaining(expectedInMessage);
                });
    }
}
