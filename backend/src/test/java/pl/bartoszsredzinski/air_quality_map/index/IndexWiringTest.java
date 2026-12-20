package pl.bartoszsredzinski.air_quality_map.index;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import pl.bartoszsredzinski.air_quality_map.measurement.Parameter;
import pl.bartoszsredzinski.air_quality_map.support.SqliteIntegrationTest;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/** Pełny kontekst aplikacji: kalkulator i konfiguracja są znajdowane przez skanowanie i czytają progi z yaml. */
class IndexWiringTest extends SqliteIntegrationTest{

    @Autowired
    private ApplicationContext context;

    @Autowired
    private AirQualityIndexCalculator calculator;

    @Autowired
    private IndexProperties properties;

    @Test
    void createsTheCalculatorAndPropertiesBeans(){
        assertThat(context.getBeansOfType(AirQualityIndexCalculator.class)).hasSize(1);
        assertThat(context.getBeansOfType(IndexProperties.class)).hasSize(1);
        assertThat(properties.maxReadingAge()).isEqualTo(Duration.ofHours(3));
    }

    @Test
    void calculatorUsesThresholdsFromApplicationYaml(){
        assertThat(calculator.level(Parameter.PM25, 20.0)).isEqualTo(EaqiLevel.MODERATE);
        assertThat(calculator.level(Parameter.O3, 181.0)).isEqualTo(EaqiLevel.EXTREMELY_POOR);
    }
}
