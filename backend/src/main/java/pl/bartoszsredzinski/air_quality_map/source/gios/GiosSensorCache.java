package pl.bartoszsredzinski.air_quality_map.source.gios;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Pamięciowy cache listy stanowisk stacji. Lista zmienia się rzadko, a bez cache'u kosztowałaby ok. 300
 * zapytań przy każdym cyklu. Gdy odświeżenie po wygaśnięciu się nie uda, zwracamy poprzednią listę
 * zamiast tracić dane stacji z powodu chwilowej awarii.
 */
class GiosSensorCache{

    private static final Logger log = LoggerFactory.getLogger(GiosSensorCache.class);

    private record Entry(List<GiosDto.Sensor> sensors, Instant loadedAt){
    }

    private final Duration ttl;
    private final Clock clock;
    private final Map<Long, Entry> entries = new ConcurrentHashMap<>();

    GiosSensorCache(Duration ttl, Clock clock){
        this.ttl = ttl;
        this.clock = clock;
    }

    List<GiosDto.Sensor> get(long stationId, Supplier<List<GiosDto.Sensor>> loader){
        Instant now = clock.instant();
        Entry entry = entries.get(stationId);
        if(entry != null && now.isBefore(entry.loadedAt()
                .plus(ttl))){
            return entry.sensors();
        }

        try{
            List<GiosDto.Sensor> loaded = List.copyOf(loader.get());
            entries.put(stationId, new Entry(loaded, now));
            return loaded;
        }catch(GiosApiException e){
            if(entry != null){
                log.warn("Could not refresh sensors of GIOS station {}, using the previous list", stationId, e);
                return entry.sensors();
            }
            throw e;
        }
    }
}
