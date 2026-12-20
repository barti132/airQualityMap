package pl.bartoszsredzinski.air_quality_map.station;

import org.junit.jupiter.api.Test;
import pl.bartoszsredzinski.air_quality_map.measurement.Parameter;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

class StationSnapshotTest{

    private static final Instant NOW = Instant.parse("2026-01-02T10:00:00Z");
    private static final StationSnapshot.Reading READING = new StationSnapshot.Reading(Parameter.PM10, 21.5, "µg/m³", NOW);

    @Test
    void copiesTheReadings(){
        List<StationSnapshot.Reading> readings = new ArrayList<>(List.of(READING));

        StationSnapshot snapshot = new StationSnapshot(1, "gios", SourceType.REFERENCE, "Kraków", 50.06, 19.94, readings);
        readings.clear();

        assertThat(snapshot.readings()).containsExactly(READING);
    }

    @Test
    void requiresSourceId(){
        assertThatNullPointerException().isThrownBy(() -> new StationSnapshot(1, null, SourceType.REFERENCE, "Kraków", 50.06, 19.94, List.of()));
    }

    @Test
    void requiresSourceType(){
        assertThatNullPointerException().isThrownBy(() -> new StationSnapshot(1, "gios", null, "Kraków", 50.06, 19.94, List.of()));
    }

    @Test
    void requiresName(){
        assertThatNullPointerException().isThrownBy(() -> new StationSnapshot(1, "gios", SourceType.REFERENCE, null, 50.06, 19.94, List.of()));
    }

    @Test
    void requiresReadings(){
        assertThatNullPointerException().isThrownBy(() -> new StationSnapshot(1, "gios", SourceType.REFERENCE, "Kraków", 50.06, 19.94, null))
                .withMessage("readings");
    }

    @Test
    void readingRequiresParameter(){
        assertThatNullPointerException().isThrownBy(() -> new StationSnapshot.Reading(null, 1.0, "µg/m³", NOW));
    }

    @Test
    void readingRequiresUnit(){
        assertThatNullPointerException().isThrownBy(() -> new StationSnapshot.Reading(Parameter.PM10, 1.0, null, NOW));
    }

    @Test
    void readingRequiresMeasurementTime(){
        assertThatNullPointerException().isThrownBy(() -> new StationSnapshot.Reading(Parameter.PM10, 1.0, "µg/m³", null));
    }
}
