package pl.bartoszsredzinski.air_quality_map.station;

import org.springframework.stereotype.Service;
import pl.bartoszsredzinski.air_quality_map.index.AirQualityIndexCalculator;
import pl.bartoszsredzinski.air_quality_map.index.IndexProperties;
import pl.bartoszsredzinski.air_quality_map.measurement.Parameter;

import java.time.Clock;
import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Składa odpowiedź dla mapy: stacje z bazy, aktualne pomiary i poziomy indeksu. Pomiar starszy niż
 * {@code aqm.index.max-reading-age} jest pomijany w odpowiedzi i nie wpływa na poziom stacji; pomiar dokładnie
 * w tym wieku jest jeszcze aktualny.
 */
@Service
public class StationService{

    private final StationQueryRepository repository;
    private final AirQualityIndexCalculator calculator;
    private final IndexProperties properties;
    private final Clock clock;

    public StationService(StationQueryRepository repository, AirQualityIndexCalculator calculator, IndexProperties properties, Clock clock){
        this.repository = repository;
        this.calculator = calculator;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * @param sourceId identyfikator źródła albo {@code null} dla wszystkich źródeł
     */
    public List<StationResponse> findStations(BoundingBox bounds, String sourceId){
        Instant oldestAccepted = clock.instant()
                .minus(properties.maxReadingAge());

        return repository.findActiveInBounds(bounds, sourceId)
                .stream()
                .map(station -> toResponse(station, oldestAccepted))
                .toList();
    }

    private StationResponse toResponse(StationSnapshot station, Instant oldestAccepted){
        List<StationSnapshot.Reading> fresh = station.readings()
                .stream()
                .filter(reading -> !reading.measuredAt()
                        .isBefore(oldestAccepted))
                .toList();

        Map<Parameter, Double> concentrations = new EnumMap<>(Parameter.class);
        fresh.forEach(reading -> concentrations.put(reading.parameter(), reading.value()));

        List<StationResponse.Reading> readings = fresh.stream()
                .map(reading -> new StationResponse.Reading(reading.parameter(), reading.value(), reading.unit(), reading.measuredAt(),
                        calculator.level(reading.parameter(), reading.value())))
                .toList();

        return new StationResponse(station.id(), station.sourceId(), station.sourceType(), station.name(), station.lat(), station.lon(),
                calculator.overall(concentrations)
                        .orElse(null), calculator.isComplete(concentrations.keySet()), readings);
    }
}
