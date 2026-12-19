package pl.bartoszsredzinski.air_quality_map.source.gios;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.web.client.RestClient;
import pl.bartoszsredzinski.air_quality_map.source.AirQualitySource;
import pl.bartoszsredzinski.air_quality_map.support.MutableClock;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static pl.bartoszsredzinski.air_quality_map.source.gios.GiosStubs.API_PREFIX;
import static pl.bartoszsredzinski.air_quality_map.source.gios.GiosStubs.badRequest;

class GiosClientConfigTest{

    @RegisterExtension
    static WireMockExtension wireMock = WireMockExtension.newInstance().options(wireMockConfig().dynamicPort()).build();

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

    // Pamięć stanowisk manualnych dostaje TTL z konfiguracji i zegar z kontekstu.
    @Test
    void remembersManualSensorsForTheConfiguredTtl(){
        MutableClock clock = new MutableClock(Instant.parse("2026-12-02T10:00:00Z"));
        badRequest(wireMock, "/data/getData/14795?size=6", GiosFixtures.read("manual-sensor-error.json"));

        new ApplicationContextRunner().withUserConfiguration(GiosClientConfig.class)
                .withBean(Clock.class, () -> clock)
                .withPropertyValues("aqm.sources.gios.enabled=true", "aqm.sources.gios.base-url=" + wireMock.baseUrl() + API_PREFIX, "aqm.sources.gios.sensor-cache-ttl=1h")
                .run(context -> {
                    GiosApiClient client = context.getBean(GiosApiClient.class);

                    client.fetchMeasurements(14795, 6);
                    clock.advance(Duration.ofMinutes(59));
                    client.fetchMeasurements(14795, 6);
                    wireMock.verify(1, getRequestedFor(urlEqualTo(API_PREFIX + "/data/getData/14795?size=6")));

                    clock.advance(Duration.ofMinutes(1));
                    client.fetchMeasurements(14795, 6);
                    wireMock.verify(2, getRequestedFor(urlEqualTo(API_PREFIX + "/data/getData/14795?size=6")));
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
