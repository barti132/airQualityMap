package pl.bartoszsredzinski.air_quality_map.support;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

/**
 * Zegar sterowany ręcznie na potrzeby testów (cache, TTL, konwersja czasu). Bezpieczny wątkowo, bo
 * adaptery odczytują czas z wielu wątków.
 */
public final class MutableClock extends Clock{

    private volatile Instant instant;

    public MutableClock(Instant start){
        this.instant = start;
    }

    public void advance(Duration duration){
        instant = instant.plus(duration);
    }

    public void set(Instant newInstant){
        instant = newInstant;
    }

    @Override
    public ZoneId getZone(){
        return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone){
        throw new UnsupportedOperationException("MutableClock works in UTC only");
    }

    @Override
    public Instant instant(){
        return instant;
    }
}
