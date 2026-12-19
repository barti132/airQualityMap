package pl.bartoszsredzinski.air_quality_map.ingest;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import pl.bartoszsredzinski.air_quality_map.measurement.Parameter;
import pl.bartoszsredzinski.air_quality_map.source.ParameterReading;
import pl.bartoszsredzinski.air_quality_map.source.StationReading;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Odrzuca oczywiste błędy danych: stacje spoza dozwolonego obszaru oraz odczyty ujemne lub większe niż
 * próg parametru. Czysta logika bez dostępu do bazy; progi pochodzą z {@link IngestProperties}.
 */
@Component
public class ReadingFilter{

    private static final Logger log = LoggerFactory.getLogger(ReadingFilter.class);

    private final IngestProperties.Bounds bounds;
    private final Map<Parameter, Double> maxValues;

    public ReadingFilter(IngestProperties properties){
        this.bounds = properties.bounds();
        this.maxValues = properties.maxValues();
    }

    public FilterResult apply(List<StationReading> stations){
        List<StationReading> accepted = new ArrayList<>();
        int rejectedStations = 0;
        int rejectedReadings = 0;

        for(StationReading station : stations){
            if(!bounds.contains(station.lat(), station.lon())){
                log.warn("Rejecting station {}: coordinates {}, {} are outside the allowed area", station.externalId(), station.lat(), station.lon());
                rejectedStations++;
                continue;
            }

            List<ParameterReading> plausible = station.readings()
                    .stream()
                    .filter(reading -> isPlausible(station, reading))
                    .toList();
            rejectedReadings += station.readings()
                    .size() - plausible.size();

            accepted.add(plausible.size() == station.readings()
                    .size() ? station : new StationReading(station.externalId(), station.name(), station.lat(), station.lon(), plausible));
        }
        return new FilterResult(List.copyOf(accepted), rejectedStations, rejectedReadings);
    }

    // Wartość równa progowi i zero są poprawne.
    private boolean isPlausible(StationReading station, ParameterReading reading){
        boolean plausible = reading.value() >= 0 && reading.value() <= maxValues.get(reading.parameter());
        if(!plausible){
            log.debug("Rejecting {} reading of station {}: value {}", reading.parameter(), station.externalId(), reading.value());
        }
        return plausible;
    }
}
