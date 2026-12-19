package pl.bartoszsredzinski.air_quality_map.source.gios;

import org.junit.jupiter.api.Test;
import pl.bartoszsredzinski.air_quality_map.support.MutableClock;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class GiosManualSensorsTest{

    private static final Duration TTL = Duration.ofHours(1);

    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-02T10:00:00Z"));
    private final GiosManualSensors manualSensors = new GiosManualSensors(TTL, clock);

    @Test
    void unknownSensorIsNotManual(){
        assertThat(manualSensors.contains(14795)).isFalse();
    }

    @Test
    void remembersSensorWithinTtl(){
        manualSensors.add(14795);
        clock.advance(TTL.minusSeconds(1));

        assertThat(manualSensors.contains(14795)).isTrue();
    }

    @Test
    void forgetsSensorOnceTtlHasPassed(){
        manualSensors.add(14795);
        clock.advance(TTL);

        assertThat(manualSensors.contains(14795)).isFalse();
        assertThat(manualSensors.contains(14795)).isFalse();
    }

    @Test
    void keepsSensorsSeparate(){
        manualSensors.add(14795);

        assertThat(manualSensors.contains(14796)).isFalse();
    }

    @Test
    void addingAgainRestartsTheTtl(){
        manualSensors.add(14795);
        clock.advance(TTL.minusSeconds(1));
        manualSensors.add(14795);
        clock.advance(TTL.minusSeconds(1));

        assertThat(manualSensors.contains(14795)).isTrue();
    }

    @Test
    void forgottenSensorCanBeRememberedAgain(){
        manualSensors.add(14795);
        clock.advance(TTL);
        manualSensors.contains(14795);

        manualSensors.add(14795);

        assertThat(manualSensors.contains(14795)).isTrue();
    }
}
