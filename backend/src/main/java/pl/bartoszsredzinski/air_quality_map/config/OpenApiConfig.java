package pl.bartoszsredzinski.air_quality_map.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Opis API w specyfikacji OpenAPI ({@code /v3/api-docs}), z której frontend generuje klienta. Wersja to wersja
 * API, a nie aplikacji.
 */
@Configuration(proxyBeanMethods = false)
public class OpenApiConfig{

    static final String TITLE = "Air Quality Map API";
    static final String VERSION = "0.1.0";

    @Bean
    OpenAPI airQualityMapOpenApi(){
        return new OpenAPI().info(new Info().title(TITLE)
                .version(VERSION)
                .description("""
                        Aktualna jakość powietrza w Polsce na podstawie danych z wielu źródeł. Poziomy to europejski \
                        indeks jakości powietrza (EAQI) wg ETC HE Report 2024/17, liczony z godzinowych stężeń; \
                        stacja ma poziom najgorszego z aktualnych parametrów. Dane stacji oficjalnych pochodzą z \
                        publicznego API Głównego Inspektoratu Ochrony Środowiska (GIOŚ, api.gios.gov.pl), a interfejs \
                        wskazuje źródło danych. Błędy mają format application/problem+json (RFC 9457)."""));
    }
}
