package pl.bartoszsredzinski.air_quality_map.ingest;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import pl.bartoszsredzinski.air_quality_map.measurement.MeasurementRepository;
import pl.bartoszsredzinski.air_quality_map.measurement.MeasurementRow;
import pl.bartoszsredzinski.air_quality_map.source.AirQualitySource;
import pl.bartoszsredzinski.air_quality_map.source.ParameterReading;
import pl.bartoszsredzinski.air_quality_map.source.SourceFetchException;
import pl.bartoszsredzinski.air_quality_map.source.StationReading;
import pl.bartoszsredzinski.air_quality_map.station.StationRepository;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Jeden cykl pobierania: dane ze źródeł, filtr, atomowy zapis. Źródła są przetwarzane po kolei, a awaria
 * jednego (także nieoczekiwany wyjątek) nie wpływa na pozostałe ani na dane już zapisane.
 */
@Service
public class IngestService{

    private static final Logger log = LoggerFactory.getLogger(IngestService.class);

    private final List<AirQualitySource> sources;
    private final StationRepository stationRepository;
    private final MeasurementRepository measurementRepository;
    private final ReadingFilter filter;
    private final TransactionTemplate transaction;
    private final Clock clock;
    private final ReentrantLock cycleLock = new ReentrantLock();

    public IngestService(List<AirQualitySource> sources, StationRepository stationRepository, MeasurementRepository measurementRepository,
                         ReadingFilter filter, PlatformTransactionManager transactionManager, Clock clock){
        this.sources = List.copyOf(sources);
        this.stationRepository = stationRepository;
        this.measurementRepository = measurementRepository;
        this.filter = filter;
        this.transaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    /**
     * Przetwarza wszystkie źródła. Gdy poprzedni cykl jeszcze trwa, pomija ten i zwraca pustą listę
     * (jedna instancja, więc wystarczy zamek w procesie).
     */
    public List<IngestResult> ingestAll(){
        if(!cycleLock.tryLock()){
            log.warn("Previous ingest cycle is still running, skipping this one");
            return List.of();
        }
        try{
            return sources.stream()
                    .map(this::ingest)
                    .toList();
        }finally{
            cycleLock.unlock();
        }
    }

    IngestResult ingest(AirQualitySource source){
        long started = System.nanoTime();
        IngestResult result;
        try{
            result = fetchAndStore(source);
        }catch(SourceFetchException e){
            log.warn("Source {} is unavailable, previous data kept: {}", source.id(), e.getMessage(), e);
            result = IngestResult.failed(source.id());
        }catch(RuntimeException e){
            log.error("Ingest of source {} failed, previous data kept", source.id(), e);
            result = IngestResult.failed(source.id());
        }

        log.info("Ingest of source {}: {}, {} stations and {} readings written, {} stations and {} readings rejected, took {} ms", source.id(),
                result.status(), result.stations(), result.readings(), result.rejectedStations(), result.rejectedReadings(),
                TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
        return result;
    }

    private IngestResult fetchAndStore(AirQualitySource source){
        // Poza transakcją: fetch() trwa minutami, a transakcja SQLite trzyma blokadę zapisu od początku.
        List<StationReading> fetched = source.fetch();

        FilterResult filtered = filter.apply(fetched);

        // Pusta lista ze źródła (GiosSource nie rzuca wtedy wyjątku) albo komplet odrzuconych stacji nie jest
        // sukcesem: deactivateAll bez upsertów wyłączyłoby całe źródło.
        if(filtered.stations()
                .isEmpty()){
            log.warn("Source {} left no stations to store ({} fetched, {} rejected), previous data kept", source.id(), fetched.size(), filtered.rejectedStations());
            return new IngestResult(source.id(), IngestResult.Status.FAILED, 0, 0, filtered.rejectedStations(), filtered.rejectedReadings());
        }

        Instant fetchedAt = clock.instant();
        return Objects.requireNonNull(transaction.execute(status -> store(source, filtered, fetchedAt)));
    }

    // Wszystko w jednej krótkiej transakcji: błąd w połowie przywraca także flagi active.
    private IngestResult store(AirQualitySource source, FilterResult filtered, Instant fetchedAt){
        String sourceId = source.id();
        stationRepository.deactivateAll(sourceId);

        List<MeasurementRow> rows = new ArrayList<>();
        for(StationReading station : filtered.stations()){
            long stationId = stationRepository.upsert(sourceId, station.externalId(), station.name(), station.lat(), station.lon(), source.type());
            for(ParameterReading reading : station.readings()){
                rows.add(new MeasurementRow(stationId, reading.parameter(), reading.value(), reading.unit(), reading.measuredAt(), fetchedAt));
            }
        }
        int written = measurementRepository.upsertAll(rows);

        return new IngestResult(sourceId, IngestResult.Status.SUCCESS, filtered.stations()
                .size(), written, filtered.rejectedStations(), filtered.rejectedReadings());
    }
}
