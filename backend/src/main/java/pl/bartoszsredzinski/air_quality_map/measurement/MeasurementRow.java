package pl.bartoszsredzinski.air_quality_map.measurement;

import java.time.Instant;
import java.util.Objects;

public record MeasurementRow(long stationId, Parameter parameter, double value, String unit, Instant measuredAt, Instant fetchedAt){

    public MeasurementRow{
        Objects.requireNonNull(parameter);
        Objects.requireNonNull(unit);
        Objects.requireNonNull(measuredAt);
        Objects.requireNonNull(fetchedAt);
    }
}
