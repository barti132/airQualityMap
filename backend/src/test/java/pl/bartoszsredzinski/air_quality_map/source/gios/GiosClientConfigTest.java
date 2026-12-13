package pl.bartoszsredzinski.air_quality_map.source.gios;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.web.client.RestClient;
import pl.bartoszsredzinski.air_quality_map.source.AirQualitySource;

import java.time.Clock;

import static org.assertj.core.api.Assertions.assertThat;

class GiosClientConfigTest{

    private final ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(GiosClientConfig.class)
            .withBean(Clock.class, Clock::systemUTC);

    @Test
    void createsNoBeansByDefault(){
        runner.run(context -> {
            assertThat(context).doesNotHaveBean(RestClient.class);
            assertThat(context).doesNotHaveBean(RetryTemplate.class);
            assertThat(context).doesNotHaveBean(GiosProperties.class);
            assertThat(context).doesNotHaveBean(AirQualitySource.class);
        });
    }

    @Test
    void createsNoBeansWhenExplicitlyDisabled(){
        runner.withPropertyValues("aqm.sources.gios.enabled=false")
                .run(context -> {
                    assertThat(context).doesNotHaveBean(RestClient.class);
                    assertThat(context).doesNotHaveBean(RetryTemplate.class);
                    assertThat(context).doesNotHaveBean(AirQualitySource.class);
                });
    }

    @Test
    void createsClientRetryTemplateAndSourceWhenEnabled(){
        runner.withPropertyValues("aqm.sources.gios.enabled=true")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(GiosProperties.class);
                    assertThat(context).hasBean("giosRestClient");
                    assertThat(context).hasBean("giosRetryTemplate");
                    assertThat(context).hasSingleBean(AirQualitySource.class);
                });
    }

    @Test
    void disabledSourceDoesNotValidateItsConfiguration(){
        runner.withPropertyValues("aqm.sources.gios.enabled=false", "aqm.sources.gios.concurrency=0")
                .run(context -> assertThat(context).hasNotFailed());
    }

    @Test
    void failsToStartWhenEnabledWithInvalidConfiguration(){
        runner.withPropertyValues("aqm.sources.gios.enabled=true", "aqm.sources.gios.concurrency=0")
                .run(context -> assertThat(context).hasFailed());
    }
}
