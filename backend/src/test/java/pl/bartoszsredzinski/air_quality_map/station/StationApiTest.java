package pl.bartoszsredzinski.air_quality_map.station;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import pl.bartoszsredzinski.air_quality_map.measurement.MeasurementRepository;
import pl.bartoszsredzinski.air_quality_map.measurement.MeasurementRow;
import pl.bartoszsredzinski.air_quality_map.measurement.Parameter;
import pl.bartoszsredzinski.air_quality_map.support.SqliteIntegrationTest;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Cały stos: HTTP, kontroler, serwis, kalkulator indeksu i zapytanie na prawdziwym SQLite. */
@AutoConfigureMockMvc
class StationApiTest extends SqliteIntegrationTest{

    private static final String UNIT = "µg/m³";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private StationRepository stations;

    @Autowired
    private MeasurementRepository measurements;

    private final Instant now = Instant.now()
            .truncatedTo(ChronoUnit.SECONDS);
    private final Instant recent = now.minus(Duration.ofMinutes(30));
    private final Instant stale = now.minus(Duration.ofHours(5));

    private void reading(long stationId, Parameter parameter, double value, Instant measuredAt){
        measurements.upsertAll(List.of(new MeasurementRow(stationId, parameter, value, UNIT, measuredAt, now)));
    }

    private void createStations(){
        long a = stations.upsert("gios", "a", "A with readings", 50.5, 19.5, SourceType.REFERENCE);
        reading(a, Parameter.NO2, 12.0, recent);
        reading(a, Parameter.PM10, 60.0, recent);

        long b = stations.upsert("gios", "b", "B only stale readings", 50.6, 19.6, SourceType.REFERENCE);
        reading(b, Parameter.PM10, 500.0, stale);

        stations.upsert("gios", "c", "C without readings", 50.7, 19.7, SourceType.REFERENCE);
        stations.upsert("gios", "d", "D outside", 52.2, 21.0, SourceType.REFERENCE);

        long e = stations.upsert("gios", "e", "E inactive", 50.9, 19.9, SourceType.REFERENCE);
        reading(e, Parameter.PM10, 10.0, recent);
        jdbc.sql("UPDATE station SET active = 0 WHERE id = ?")
                .param(e)
                .update();

        long f = stations.upsert("sensor", "f", "F citizen", 50.8, 19.8, SourceType.LOW_COST);
        reading(f, Parameter.PM25, 3.0, recent);
    }

    @Test
    void returnsStationsWithFreshReadingsAndIndexLevels() throws Exception{
        createStations();

        mockMvc.perform(get("/api/stations").param("bbox", "19,50,20,51"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[0].name").value("A with readings"))
                .andExpect(jsonPath("$[0].sourceId").value("gios"))
                .andExpect(jsonPath("$[0].sourceType").value("REFERENCE"))
                .andExpect(jsonPath("$[0].lat").value(50.5))
                .andExpect(jsonPath("$[0].lon").value(19.5))
                .andExpect(jsonPath("$[0].level").value("MODERATE"))
                .andExpect(jsonPath("$[0].complete").value(true))
                .andExpect(jsonPath("$[0].readings.length()").value(2))
                .andExpect(jsonPath("$[0].readings[0].parameter").value("PM10"))
                .andExpect(jsonPath("$[0].readings[0].value").value(60.0))
                .andExpect(jsonPath("$[0].readings[0].unit").value(UNIT))
                .andExpect(jsonPath("$[0].readings[0].measuredAt").value(recent.toString()))
                .andExpect(jsonPath("$[0].readings[0].level").value("MODERATE"))
                .andExpect(jsonPath("$[0].readings[1].parameter").value("NO2"))
                .andExpect(jsonPath("$[0].readings[1].level").value("FAIR"))
                .andExpect(jsonPath("$[1].name").value("B only stale readings"))
                .andExpect(jsonPath("$[1].level").value(nullValue()))
                .andExpect(jsonPath("$[1].complete").value(false))
                .andExpect(jsonPath("$[1].readings.length()").value(0))
                .andExpect(jsonPath("$[2].name").value("C without readings"))
                .andExpect(jsonPath("$[2].level").value(nullValue()))
                .andExpect(jsonPath("$[3].name").value("F citizen"))
                .andExpect(jsonPath("$[3].sourceType").value("LOW_COST"))
                .andExpect(jsonPath("$[3].level").value("GOOD"))
                .andExpect(jsonPath("$[3].complete").value(false));
    }

    @Test
    void filtersBySource() throws Exception{
        createStations();

        mockMvc.perform(get("/api/stations").param("bbox", "19,50,20,51")
                        .param("source", "sensor"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("F citizen"));
    }

    @Test
    void returnsAnEmptyArrayForAnEmptyArea() throws Exception{
        createStations();

        mockMvc.perform(get("/api/stations").param("bbox", "0,0,1,1"))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }

    @Test
    void invalidBboxIsAProblemDetail() throws Exception{
        mockMvc.perform(get("/api/stations").param("bbox", "14,49,24"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Invalid bounding box"));
    }

    @Test
    void unknownPathIsAProblemDetail() throws Exception{
        mockMvc.perform(get("/api/nope"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404));
    }

    // Globalny advice nie może psuć Actuatora, z którego korzysta healthcheck kontenera.
    @Test
    void actuatorHealthStillWorks() throws Exception{
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("UP")));
    }
}
