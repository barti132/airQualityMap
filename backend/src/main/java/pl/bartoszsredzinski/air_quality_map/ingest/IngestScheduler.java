package pl.bartoszsredzinski.air_quality_map.ingest;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Uruchamia cykl pobierania cyklicznie. {@code fixedDelay}, bo cykl trwa minuty (ok. tysiąca zapytań),
 * a interwał ma liczyć się od jego końca. Czasy w formacie ISO-8601 ({@code PT30M}).
 */
@Component
@ConditionalOnProperty(name = "aqm.ingest.scheduler-enabled", havingValue = "true")
class IngestScheduler{

    private final IngestService service;

    IngestScheduler(IngestService service){
        this.service = service;
    }

    @Scheduled(fixedDelayString = "${aqm.ingest.interval}", initialDelayString = "${aqm.ingest.initial-delay}")
    void run(){
        service.ingestAll();
    }
}
