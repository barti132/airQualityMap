package pl.bartoszsredzinski.air_quality_map.measurement;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThatNullPointerException;

class MeasurementRowTest{

    private static final Instant NOW = Instant.parse("2026-01-02T10:00:00Z");

    @Test
    void requiresParameter(){
        assertThatNullPointerException().isThrownBy(() -> new MeasurementRow(1, null, 1.0, "µg/m³", NOW, NOW));
    }

    @Test
    void requiresUnit(){
        assertThatNullPointerException().isThrownBy(() -> new MeasurementRow(1, Parameter.PM10, 1.0, null, NOW, NOW));
    }

    @Test
    void requiresMeasurementTime(){
        assertThatNullPointerException().isThrownBy(() -> new MeasurementRow(1, Parameter.PM10, 1.0, "µg/m³", null, NOW));
    }

    @Test
    void requiresFetchTime(){
        assertThatNullPointerException().isThrownBy(() -> new MeasurementRow(1, Parameter.PM10, 1.0, "µg/m³", NOW, null));
    }
}
