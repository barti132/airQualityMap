package pl.bartoszsredzinski.air_quality_map.source.gios;

import org.junit.jupiter.api.Test;
import pl.bartoszsredzinski.air_quality_map.support.MutableClock;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GiosSensorCacheTest{

    private static final Duration TTL = Duration.ofHours(1);

    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-02T10:00:00Z"));
    private final GiosSensorCache cache = new GiosSensorCache(TTL, clock);
    private final AtomicInteger loads = new AtomicInteger();

    private List<GiosDto.Sensor> load(String indicator){
        loads.incrementAndGet();
        return List.of(new GiosDto.Sensor(1, indicator));
    }

    @Test
    void loadsOnlyOnceWithinTtl(){
        cache.get(11, () -> load("NO2"));
        clock.advance(TTL.minusSeconds(1));
        List<GiosDto.Sensor> second = cache.get(11, () -> load("PM10"));

        assertThat(loads).hasValue(1);
        assertThat(second).extracting(GiosDto.Sensor::indicatorCode).containsExactly("NO2");
    }

    @Test
    void reloadsOnceTtlHasPassed(){
        cache.get(11, () -> load("NO2"));
        clock.advance(TTL);
        List<GiosDto.Sensor> reloaded = cache.get(11, () -> load("PM10"));

        assertThat(loads).hasValue(2);
        assertThat(reloaded).extracting(GiosDto.Sensor::indicatorCode).containsExactly("PM10");
    }

    @Test
    void keepsStationsSeparate(){
        cache.get(11, () -> load("NO2"));
        List<GiosDto.Sensor> other = cache.get(16, () -> load("PM10"));

        assertThat(loads).hasValue(2);
        assertThat(other).extracting(GiosDto.Sensor::indicatorCode).containsExactly("PM10");
    }

    @Test
    void usesPreviousListWhenRefreshFailsAndRetriesNextTime(){
        cache.get(11, () -> load("NO2"));
        clock.advance(TTL);

        List<GiosDto.Sensor> stale = cache.get(11, () -> {
            loads.incrementAndGet();
            throw new GiosApiException("down", null);
        });
        List<GiosDto.Sensor> recovered = cache.get(11, () -> load("PM10"));

        assertThat(stale).extracting(GiosDto.Sensor::indicatorCode).containsExactly("NO2");
        assertThat(recovered).extracting(GiosDto.Sensor::indicatorCode).containsExactly("PM10");
        assertThat(loads).hasValue(3);
    }

    @Test
    void propagatesFailureWhenThereIsNothingCached(){
        assertThatThrownBy(() -> cache.get(11, () -> {
            throw new GiosApiException("down", null);
        })).isInstanceOf(GiosApiException.class);
    }
}
