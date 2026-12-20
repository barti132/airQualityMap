package pl.bartoszsredzinski.air_quality_map.station;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pl.bartoszsredzinski.air_quality_map.index.EaqiLevel;
import pl.bartoszsredzinski.air_quality_map.measurement.Parameter;

import java.time.Instant;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(StationController.class)
class StationControllerTest{

    private static final BoundingBox POLAND = new BoundingBox(14.0, 49.0, 24.3, 55.0);

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private StationService service;

    @Test
    void returnsTheStationsAsJson() throws Exception{
        Instant measuredAt = Instant.parse("2026-12-19T22:00:00Z");
        when(service.findStations(POLAND, null)).thenReturn(List.of(new StationResponse(1, "gios", SourceType.REFERENCE, "Kraków, Bujaka", 50.06, 19.94, EaqiLevel.FAIR, true,
                List.of(new StationResponse.Reading(Parameter.PM10, 21.5, "µg/m³", measuredAt, EaqiLevel.FAIR)))));

        mockMvc.perform(get("/api/stations").param("bbox", "14,49,24.3,55"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].sourceId").value("gios"))
                .andExpect(jsonPath("$[0].sourceType").value("REFERENCE"))
                .andExpect(jsonPath("$[0].name").value("Kraków, Bujaka"))
                .andExpect(jsonPath("$[0].lat").value(50.06))
                .andExpect(jsonPath("$[0].lon").value(19.94))
                .andExpect(jsonPath("$[0].level").value("FAIR"))
                .andExpect(jsonPath("$[0].complete").value(true))
                .andExpect(jsonPath("$[0].readings[0].parameter").value("PM10"))
                .andExpect(jsonPath("$[0].readings[0].value").value(21.5))
                .andExpect(jsonPath("$[0].readings[0].unit").value("µg/m³"))
                .andExpect(jsonPath("$[0].readings[0].measuredAt").value("2026-12-19T22:00:00Z"))
                .andExpect(jsonPath("$[0].readings[0].level").value("FAIR"));
    }

    @Test
    void returnsAnExplicitNullLevelForAStationWithoutFreshReadings() throws Exception{
        when(service.findStations(POLAND, null)).thenReturn(List.of(new StationResponse(2, "gios", SourceType.REFERENCE, "Manual", 50.0, 19.0, null, false, List.of())));

        mockMvc.perform(get("/api/stations").param("bbox", "14,49,24.3,55"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].level").value(nullValue()))
                .andExpect(jsonPath("$[0].complete").value(false))
                .andExpect(jsonPath("$[0].readings.length()").value(0));
    }

    @Test
    void returnsAnEmptyArrayWhenThereAreNoStations() throws Exception{
        when(service.findStations(POLAND, null)).thenReturn(List.of());

        mockMvc.perform(get("/api/stations").param("bbox", "14,49,24.3,55"))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }

    @Test
    void passesTheParsedBoundsAndTheSourceToTheService() throws Exception{
        when(service.findStations(new BoundingBox(-10.5, -20.0, 30.0, 40.25), "gios")).thenReturn(List.of());

        mockMvc.perform(get("/api/stations").param("bbox", " -10.5 , -20 ,30, 40.25 ")
                        .param("source", "gios"))
                .andExpect(status().isOk());

        verify(service).findStations(new BoundingBox(-10.5, -20.0, 30.0, 40.25), "gios");
    }

    @ParameterizedTest
    @ValueSource(strings = {"gios", "sensor-community", "A_b-9", "x"})
    void acceptsPlainSourceIds(String source) throws Exception{
        when(service.findStations(POLAND, source)).thenReturn(List.of());

        mockMvc.perform(get("/api/stations").param("bbox", "14,49,24.3,55")
                        .param("source", source))
                .andExpect(status().isOk());
    }

    @Test
    void omittedSourceMeansAllSources() throws Exception{
        mockMvc.perform(get("/api/stations").param("bbox", "14,49,24.3,55"))
                .andExpect(status().isOk());

        verify(service).findStations(any(BoundingBox.class), isNull());
    }

    @Test
    void missingBboxIsABadRequest() throws Exception{
        mockMvc.perform(get("/api/stations"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail").value(containsString("bbox")));

        verifyNoInteractions(service);
    }

    @ParameterizedTest(name = "bbox=\"{0}\"")
    @CsvSource(delimiter = '|', value = {"abc|four comma-separated numbers", "14,49,24|four comma-separated numbers", "14,49,24,55,1|four comma-separated numbers",
            "a,49,24,55|bbox value 1 is not a decimal number", "14,49,24,1e1|bbox value 4 is not a decimal number", "NaN,49,24,55|bbox value 1 is not a decimal number",
            "14,49,24,95|maxLat must be between", "25,49,24,55|minLon must not exceed maxLon"})
    void invalidBboxIsABadRequestWithAnExplanation(String bbox, String expectedDetail) throws Exception{
        mockMvc.perform(get("/api/stations").param("bbox", bbox))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.title").value("Invalid bounding box"))
                .andExpect(jsonPath("$.detail").value(containsString(expectedDetail)));

        verifyNoInteractions(service);
    }

    @Test
    void emptyBboxIsABadRequest() throws Exception{
        mockMvc.perform(get("/api/stations").param("bbox", ""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Invalid bounding box"));

        verifyNoInteractions(service);
    }

    @ParameterizedTest(name = "source=\"{0}\"")
    @ValueSource(strings = {"", "bad source", "gios;drop", "ąę", "x/y"})
    void invalidSourceIsABadRequest(String source) throws Exception{
        mockMvc.perform(get("/api/stations").param("bbox", "14,49,24.3,55")
                        .param("source", source))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400));

        verifyNoInteractions(service);
    }

    @Test
    void tooLongSourceIsABadRequest() throws Exception{
        mockMvc.perform(get("/api/stations").param("bbox", "14,49,24.3,55")
                        .param("source", "a".repeat(51)))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void sourceOfMaximumLengthIsAccepted() throws Exception{
        String source = "a".repeat(50);
        when(service.findStations(POLAND, source)).thenReturn(List.of());

        mockMvc.perform(get("/api/stations").param("bbox", "14,49,24.3,55")
                        .param("source", source))
                .andExpect(status().isOk());
    }

    @Test
    void unsupportedMethodIsAProblemDetail() throws Exception{
        mockMvc.perform(post("/api/stations").param("bbox", "14,49,24.3,55"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(405));
    }

    // Endpoint deklaruje produces=application/json, więc inny typ odpowiedzi jest niedostępny.
    @Test
    void clientThatAcceptsOnlyXmlGetsNotAcceptable() throws Exception{
        mockMvc.perform(get("/api/stations").param("bbox", "14,49,24.3,55")
                        .accept(MediaType.APPLICATION_XML))
                .andExpect(status().isNotAcceptable());

        verifyNoInteractions(service);
    }

    @Test
    void unknownPathIsAProblemDetail() throws Exception{
        mockMvc.perform(get("/api/nope"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void unexpectedFailureIsAnOpaqueProblemDetail() throws Exception{
        when(service.findStations(POLAND, null)).thenThrow(new IllegalStateException("secret internals"));

        mockMvc.perform(get("/api/stations").param("bbox", "14,49,24.3,55"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.title").value("Internal server error"))
                .andExpect(jsonPath("$.detail").value("Unexpected error"))
                .andExpect(content().string(not(containsString("secret"))));
    }
}
