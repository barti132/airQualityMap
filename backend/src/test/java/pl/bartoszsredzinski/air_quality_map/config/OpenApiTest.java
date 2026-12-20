package pl.bartoszsredzinski.air_quality_map.config;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import pl.bartoszsredzinski.air_quality_map.index.EaqiLevel;
import pl.bartoszsredzinski.air_quality_map.measurement.Parameter;
import pl.bartoszsredzinski.air_quality_map.station.BoundingBox;
import pl.bartoszsredzinski.air_quality_map.station.SourceType;
import pl.bartoszsredzinski.air_quality_map.support.SqliteIntegrationTest;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Specyfikacja OpenAPI to kontrakt, z którego frontend generuje klienta, więc pilnujemy jej treści, a nie tylko tego,
 * że endpoint odpowiada.
 */
@AutoConfigureMockMvc
class OpenApiTest extends SqliteIntegrationTest{

    private static final String OPERATION = "$.paths['/api/stations'].get";
    private static final String STATION = "$.components.schemas.StationResponse";
    private static final String READING = "$.components.schemas.StationReading";

    @Autowired
    private MockMvc mockMvc;

    private static String[] names(Enum<?>[] values){
        return Arrays.stream(values)
                .map(Enum::name)
                .toArray(String[]::new);
    }

    @Test
    void servesTheSpecificationAsJson() throws Exception{
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.openapi").value(startsWith("3.")))
                .andExpect(jsonPath("$.info.title").value("Air Quality Map API"))
                .andExpect(jsonPath("$.info.version").value("0.1.0"))
                .andExpect(jsonPath("$.info.description").value(containsString("GIOŚ")))
                .andExpect(jsonPath("$.info.description").value(containsString("application/problem+json")));
    }

    @Test
    void documentsOnlyTheApiOfTheApplication() throws Exception{
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(jsonPath("$.paths.length()").value(1))
                .andExpect(jsonPath("$.paths['/api/stations'].get").exists())
                .andExpect(jsonPath("$.paths['/api/stations'].post").doesNotExist());
    }

    @Test
    void describesTheOperation() throws Exception{
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(jsonPath(OPERATION + ".operationId").value("listStations"))
                .andExpect(jsonPath(OPERATION + ".tags[0]").value("Stacje"))
                .andExpect(jsonPath(OPERATION + ".summary").value("Stacje w obszarze mapy"));
    }

    @Test
    void describesTheParameters() throws Exception{
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(jsonPath(OPERATION + ".parameters.length()").value(2))
                .andExpect(jsonPath(OPERATION + ".parameters[0].name").value("bbox"))
                .andExpect(jsonPath(OPERATION + ".parameters[0].in").value("query"))
                .andExpect(jsonPath(OPERATION + ".parameters[0].required").value(true))
                .andExpect(jsonPath(OPERATION + ".parameters[0].description").value(containsString("minLon,minLat,maxLon,maxLat")))
                .andExpect(jsonPath(OPERATION + ".parameters[1].name").value("source"))
                .andExpect(jsonPath(OPERATION + ".parameters[1].required").value(false))
                .andExpect(jsonPath(OPERATION + ".parameters[1].schema.pattern").value("[A-Za-z0-9_-]{1,50}"));
    }

    // Przykład w dokumentacji ma być taki, który parser naprawdę przyjmuje.
    @Test
    void theDocumentedBboxExampleIsAcceptedByTheParser() throws Exception{
        String body = mockMvc.perform(get("/v3/api-docs"))
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        String example = JsonPath.read(body, OPERATION + ".parameters[0].example");

        assertThat(BoundingBox.parse(example)).isNotNull();
    }

    @Test
    void declaresTheJsonResponseAndTheProblemResponses() throws Exception{
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(jsonPath(OPERATION + ".responses['200'].content['application/json'].schema.type").value("array"))
                .andExpect(jsonPath(OPERATION + ".responses['200'].content['application/json'].schema.items['$ref']").value("#/components/schemas/StationResponse"))
                .andExpect(jsonPath(OPERATION + ".responses['200'].content['*/*']").doesNotExist())
                .andExpect(jsonPath(OPERATION + ".responses['400'].content['application/problem+json'].schema['$ref']").value("#/components/schemas/ProblemDetail"))
                .andExpect(jsonPath(OPERATION + ".responses['500'].content['application/problem+json'].schema['$ref']").value("#/components/schemas/ProblemDetail"));
    }

    @Test
    void everyResponseFieldIsRequired() throws Exception{
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(jsonPath(STATION + ".required").value(containsInAnyOrder("id", "sourceId", "sourceType", "name", "lat", "lon", "level", "complete", "readings")))
                .andExpect(jsonPath(READING + ".required").value(containsInAnyOrder("parameter", "value", "unit", "measuredAt", "level")));
    }

    // level jest wymagany, ale może być null (stacja bez aktualnych pomiarów).
    @Test
    void stationLevelMayBeNull() throws Exception{
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(jsonPath(STATION + ".properties.level.type").value(hasItems("string", "null")));
    }

    @Test
    void readingLevelIsNeverNull() throws Exception{
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(jsonPath(READING + ".properties.level.type").value("string"));
    }

    @Test
    void measurementTimeIsADateTime() throws Exception{
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(jsonPath(READING + ".properties.measuredAt.format").value("date-time"));
    }

    // Wartości enumów w specyfikacji mają się zgadzać z kodem, bo z nich powstaje klient.
    @Test
    void enumValuesMatchTheJavaEnums() throws Exception{
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(jsonPath(STATION + ".properties.level.enum").value(contains(names(EaqiLevel.values()))))
                .andExpect(jsonPath(READING + ".properties.level.enum").value(contains(names(EaqiLevel.values()))))
                .andExpect(jsonPath(READING + ".properties.parameter.enum").value(contains(names(Parameter.values()))))
                .andExpect(jsonPath(STATION + ".properties.sourceType.enum").value(contains(names(SourceType.values()))));
    }

    @Test
    void schemasHaveStableNamesForTheGeneratedClient() throws Exception{
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(jsonPath("$.components.schemas.length()").value(3))
                .andExpect(jsonPath(STATION).exists())
                .andExpect(jsonPath(READING).exists())
                .andExpect(jsonPath("$.components.schemas.ProblemDetail").exists())
                .andExpect(jsonPath("$.components.schemas.Reading").doesNotExist());
    }

    @Test
    void swaggerUiIsAvailableOutsideProduction() throws Exception{
        mockMvc.perform(get("/swagger-ui/index.html"))
                .andExpect(status().isOk());
    }
}
