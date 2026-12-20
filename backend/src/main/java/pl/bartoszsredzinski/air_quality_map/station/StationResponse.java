package pl.bartoszsredzinski.air_quality_map.station;

import io.swagger.v3.oas.annotations.media.Schema;
import pl.bartoszsredzinski.air_quality_map.index.EaqiLevel;
import pl.bartoszsredzinski.air_quality_map.measurement.Parameter;

import java.time.Instant;
import java.util.List;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

/**
 * Stacja w odpowiedzi {@code GET /api/stations}. Zawiera tylko aktualne pomiary (nie starsze niż
 * {@code aqm.index.max-reading-age}); poziomy to nazwy {@link EaqiLevel}, a kolory dobiera frontend.
 * Adnotacje {@code @Schema} opisują pola w specyfikacji OpenAPI, z której generowany jest klient.
 *
 * @param level    najgorszy poziom spośród aktualnych pomiarów albo {@code null}, gdy stacja nie ma aktualnych pomiarów
 * @param complete czy stacja ma parametry wystarczające do pełnego indeksu (PM2.5 lub PM10 oraz NO2)
 */
@Schema(description = "Stacja pomiarowa z aktualnymi pomiarami i poziomem indeksu")
public record StationResponse(
        @Schema(description = "Identyfikator stacji", requiredMode = REQUIRED) long id,
        @Schema(description = "Identyfikator źródła danych", example = "gios", requiredMode = REQUIRED) String sourceId,
        @Schema(description = "Typ źródła: REFERENCE to stacje oficjalne, LOW_COST to czujniki obywatelskie (mniej wiarygodne)", requiredMode = REQUIRED) SourceType sourceType,
        @Schema(description = "Nazwa stacji", requiredMode = REQUIRED) String name,
        @Schema(description = "Szerokość geograficzna (WGS84)", requiredMode = REQUIRED) double lat,
        @Schema(description = "Długość geograficzna (WGS84)", requiredMode = REQUIRED) double lon,
        @Schema(description = "Najgorszy poziom EAQI spośród aktualnych pomiarów; null, gdy stacja nie ma aktualnych pomiarów", nullable = true, requiredMode = REQUIRED) EaqiLevel level,
        @Schema(description = "Czy stacja ma parametry wystarczające do pełnego indeksu (PM2.5 lub PM10 oraz NO2)", requiredMode = REQUIRED) boolean complete,
        @Schema(description = "Aktualne pomiary, po jednym na parametr, w kolejności PM2.5, PM10, NO2, O3, SO2", requiredMode = REQUIRED) List<Reading> readings){

    /**
     * @param measuredAt czas pomiaru w UTC (ISO-8601 w JSON)
     * @param level      poziom EAQI tego parametru
     */
    @Schema(name = "StationReading", description = "Ostatni aktualny pomiar jednego parametru")
    public record Reading(
            @Schema(description = "Mierzony parametr", requiredMode = REQUIRED) Parameter parameter,
            @Schema(description = "Stężenie w jednostce unit", requiredMode = REQUIRED) double value,
            @Schema(description = "Jednostka stężenia", example = "µg/m³", requiredMode = REQUIRED) String unit,
            @Schema(description = "Czas pomiaru w UTC", requiredMode = REQUIRED) Instant measuredAt,
            @Schema(description = "Poziom EAQI tego parametru", requiredMode = REQUIRED) EaqiLevel level){
    }
}
