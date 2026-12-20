package pl.bartoszsredzinski.air_quality_map.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import pl.bartoszsredzinski.air_quality_map.support.SqliteIntegrationTest;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Na produkcji nie wystawiamy interfejsu Swagger UI, ale specyfikacja zostaje (z niej powstaje klient). */
@AutoConfigureMockMvc
@ActiveProfiles("prod")
class OpenApiProductionTest extends SqliteIntegrationTest{

    @Autowired
    private MockMvc mockMvc;

    @Test
    void swaggerUiIsDisabled() throws Exception{
        mockMvc.perform(get("/swagger-ui/index.html"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/swagger-ui.html"))
                .andExpect(status().isNotFound());
    }

    @Test
    void theSpecificationIsStillServed() throws Exception{
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk());
    }
}
