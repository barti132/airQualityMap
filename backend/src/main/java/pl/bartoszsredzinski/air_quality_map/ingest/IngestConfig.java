package pl.bartoszsredzinski.air_quality_map.ingest;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * {@code @EnableScheduling} jest bezpieczne bez żadnego zadania: cykl uruchamia dopiero
 * {@link IngestScheduler}, który włącza właściwość {@code aqm.ingest.scheduler-enabled}.
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@EnableConfigurationProperties(IngestProperties.class)
public class IngestConfig{
}
