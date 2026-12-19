package pl.bartoszsredzinski.air_quality_map.source.gios;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Pamięć stanowisk manualnych. API odpowiada na pytanie o ich bieżące pomiary kodem 400, a takie pytania
 * stanowiły ponad jedną czwartą zapytań o pomiary w cyklu. Wpis wygasa po TTL, więc stanowisko, które
 * przestanie być manualne, wróci do pobierania.
 */
class GiosManualSensors{

    private final Duration ttl;
    private final Clock clock;
    private final Map<Long, Instant> rememberedAt = new ConcurrentHashMap<>();

    GiosManualSensors(Duration ttl, Clock clock){
        this.ttl = ttl;
        this.clock = clock;
    }

    boolean contains(long sensorId){
        Instant remembered = rememberedAt.get(sensorId);
        if(remembered == null){
            return false;
        }
        if(clock.instant()
                .isBefore(remembered.plus(ttl))){
            return true;
        }

        rememberedAt.remove(sensorId, remembered);
        return false;
    }

    void add(long sensorId){
        rememberedAt.put(sensorId, clock.instant());
    }
}
