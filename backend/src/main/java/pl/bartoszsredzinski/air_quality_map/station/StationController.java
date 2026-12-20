package pl.bartoszsredzinski.air_quality_map.station;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * {@code GET /api/stations?bbox=minLon,minLat,maxLon,maxLat[&source=gios]}: stacje w widocznym obszarze mapy
 * z aktualnymi pomiarami i poziomem indeksu. Kontroler tylko parsuje wejście; reszta jest w {@link StationService}.
 */
@Tag(name = "Stacje", description = "Stacje pomiarowe z aktualnymi pomiarami i poziomem indeksu jakości powietrza")
@RestController
@RequestMapping("/api/stations")
public class StationController{

    private final StationService service;

    public StationController(StationService service){
        this.service = service;
    }

    @Operation(operationId = "listStations", summary = "Stacje w obszarze mapy", description = """
            Aktywne stacje w prostokącie (brzegi należą do obszaru), posortowane po identyfikatorze. Każda stacja ma \
            tylko aktualne pomiary (nie starsze niż aqm.index.max-reading-age), a stacja bez aktualnych pomiarów \
            ma level równy null i pustą listę readings.""")
    @ApiResponse(responseCode = "200", description = "Stacje w obszarze (może być pusta lista)", content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, array = @ArraySchema(schema = @Schema(implementation = StationResponse.class))))
    @ApiResponse(responseCode = "400", description = "Brak albo niepoprawny parametr bbox lub source", content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "500", description = "Nieoczekiwany błąd serwera", content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    public List<StationResponse> stations(
            @Parameter(description = "Obszar w stopniach: minLon,minLat,maxLon,maxLat. Cztery liczby dziesiętne rozdzielone przecinkami (bez notacji wykładniczej), długość od -180 do 180, szerokość od -90 do 90, minimum nie większe od maksimum.", example = "19.8,49.9,20.2,50.2")
            @RequestParam String bbox,
            @Parameter(description = "Identyfikator źródła danych (litery, cyfry, _ i -, do 50 znaków); bez niego wszystkie źródła.", example = "gios")
            @RequestParam(required = false) @Pattern(regexp = "[A-Za-z0-9_-]{1,50}") String source){
        return service.findStations(BoundingBox.parse(bbox), source);
    }
}
