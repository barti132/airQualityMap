package pl.bartoszsredzinski.air_quality_map.station;

import pl.bartoszsredzinski.air_quality_map.index.EaqiLevel;
import pl.bartoszsredzinski.air_quality_map.measurement.Parameter;

import java.time.Instant;
import java.util.List;

/**
 * Stacja w odpowiedzi {@code GET /api/stations}. Zawiera tylko aktualne pomiary (nie starsze niż
 * {@code aqm.index.max-reading-age}); poziomy to nazwy {@link EaqiLevel}, a kolory dobiera frontend.
 *
 * @param level    najgorszy poziom spośród aktualnych pomiarów albo {@code null}, gdy stacja nie ma aktualnych pomiarów
 * @param complete czy stacja ma parametry wystarczające do pełnego indeksu (PM2.5 lub PM10 oraz NO2)
 */
public record StationResponse(long id, String sourceId, SourceType sourceType, String name, double lat, double lon, EaqiLevel level, boolean complete, List<Reading> readings){

    /**
     * @param measuredAt czas pomiaru w UTC (ISO-8601 w JSON)
     * @param level      poziom EAQI tego parametru
     */
    public record Reading(Parameter parameter, double value, String unit, Instant measuredAt, EaqiLevel level){
    }
}
