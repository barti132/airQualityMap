package pl.bartoszsredzinski.air_quality_map.station;

import pl.bartoszsredzinski.air_quality_map.measurement.Parameter;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Stacja z ostatnim pomiarem każdego parametru, czyli to, czego potrzebuje mapa. Wiek pomiarów i poziomy
 * indeksu to sprawa warstwy wyżej; stacja bez pomiarów ma pustą listę.
 */
public record StationSnapshot(long id, String sourceId, SourceType sourceType, String name, double lat, double lon, List<Reading> readings){

    public StationSnapshot{
        Objects.requireNonNull(sourceId, "sourceId");
        Objects.requireNonNull(sourceType, "sourceType");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(readings, "readings");

        // Kopia defensywna, jak w StationReading.
        readings = List.copyOf(readings);
    }

    public record Reading(Parameter parameter, double value, String unit, Instant measuredAt){

        public Reading{
            Objects.requireNonNull(parameter, "parameter");
            Objects.requireNonNull(unit, "unit");
            Objects.requireNonNull(measuredAt, "measuredAt");
        }
    }
}
