package pl.bartoszsredzinski.air_quality_map.ingest;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.ScheduledAnnotationBeanPostProcessor;
import org.springframework.scheduling.config.FixedDelayTask;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class IngestSchedulerTest{

    private final ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(IngestConfig.class, ServiceConfig.class, IngestScheduler.class);

    @Configuration(proxyBeanMethods = false)
    static class ServiceConfig{

        @Bean
        IngestService ingestService(){
            return mock(IngestService.class);
        }
    }

    @Test
    void isAbsentWhenThePropertyIsMissing(){
        runner.run(context -> assertThat(context).doesNotHaveBean(IngestScheduler.class));
    }

    @Test
    void isAbsentWhenSchedulingIsDisabled(){
        runner.withPropertyValues("aqm.ingest.scheduler-enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(IngestScheduler.class));
    }

    @Test
    void runsTheIngestCycleOfTheService(){
        runner.withPropertyValues("aqm.ingest.scheduler-enabled=true", "aqm.ingest.interval=PT2H", "aqm.ingest.initial-delay=PT1H")
                .run(context -> {
                    context.getBean(IngestScheduler.class)
                            .run();

                    verify(context.getBean(IngestService.class)).ingestAll();
                });
    }

    @Test
    void schedulesTheCycleWithTheConfiguredDelays(){
        runner.withPropertyValues("aqm.ingest.scheduler-enabled=true", "aqm.ingest.interval=PT2H", "aqm.ingest.initial-delay=PT1H")
                .run(context -> assertThat(fixedDelayTasks(context.getBean(ScheduledAnnotationBeanPostProcessor.class))).singleElement()
                        .satisfies(task -> {
                            assertThat(task.getIntervalDuration()).isEqualTo(Duration.ofHours(2));
                            assertThat(task.getInitialDelayDuration()).isEqualTo(Duration.ofHours(1));
                            assertThat(task.getRunnable()).hasToString(IngestScheduler.class.getName() + ".run");
                        }));
    }

    @Test
    void applicationYamlSchedulesTheCycleEveryThirtyMinutes(){
        runner.withInitializer(new ConfigDataApplicationContextInitializer())
                .run(context -> assertThat(fixedDelayTasks(context.getBean(ScheduledAnnotationBeanPostProcessor.class))).singleElement()
                        .satisfies(task -> {
                            assertThat(task.getIntervalDuration()).isEqualTo(Duration.ofMinutes(30));
                            assertThat(task.getInitialDelayDuration()).isEqualTo(Duration.ofSeconds(5));
                        }));
    }

    private static List<FixedDelayTask> fixedDelayTasks(ScheduledAnnotationBeanPostProcessor processor){
        return processor.getScheduledTasks()
                .stream()
                .map(scheduled -> scheduled.getTask())
                .filter(FixedDelayTask.class::isInstance)
                .map(FixedDelayTask.class::cast)
                .toList();
    }
}
