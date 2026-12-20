package pl.bartoszsredzinski.air_quality_map.station;

import jakarta.validation.constraints.Pattern;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * {@code GET /api/stations?bbox=minLon,minLat,maxLon,maxLat[&source=gios]}: stacje w widocznym obszarze mapy
 * z aktualnymi pomiarami i poziomem indeksu. Kontroler tylko parsuje wejście; reszta jest w {@link StationService}.
 */
@RestController
@RequestMapping("/api/stations")
public class StationController{

    private final StationService service;

    public StationController(StationService service){
        this.service = service;
    }

    @GetMapping
    public List<StationResponse> stations(@RequestParam String bbox, @RequestParam(required = false) @Pattern(regexp = "[A-Za-z0-9_-]{1,50}") String source){
        return service.findStations(BoundingBox.parse(bbox), source);
    }
}
