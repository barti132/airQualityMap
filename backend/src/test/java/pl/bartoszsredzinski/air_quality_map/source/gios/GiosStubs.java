package pl.bartoszsredzinski.air_quality_map.source.gios;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;

/**
 * Stuby WireMock i budowniczowie małych odpowiedzi JSON-LD w kształcie API GIOŚ v1. Większe odpowiedzi
 * (stanowiska, pomiary) pochodzą z prawdziwych fixture'ów, patrz {@link GiosFixtures}.
 */
final class GiosStubs{

    static final String API_PREFIX = "/pjp-api/v1/rest";

    private GiosStubs(){
    }

    /** Odpowiedź 200 w formacie, w jakim GIOŚ naprawdę odpowiada. */
    static void ok(WireMockExtension wireMock, String path, String body){
        wireMock.stubFor(get(urlEqualTo(API_PREFIX + path)).willReturn(aResponse().withStatus(200)
                .withHeader("Content-Type", "application/ld+json;charset=utf-8")
                .withBody(body)));
    }

    static void status(WireMockExtension wireMock, String path, int status){
        wireMock.stubFor(get(urlEqualTo(API_PREFIX + path)).willReturn(aResponse().withStatus(status)));
    }

    /** Błąd 400 z treścią błędu API (jak dla stanowiska manualnego). */
    static void badRequest(WireMockExtension wireMock, String path, String body){
        wireMock.stubFor(get(urlEqualTo(API_PREFIX + path)).willReturn(aResponse().withStatus(400)
                .withHeader("Content-Type", "application/json;charset=utf-8")
                .withBody(body)));
    }

    static String station(long id, String name, String lat, String lon){
        return """
                {"Identyfikator stacji":%d,"Nazwa stacji":"%s","WGS84 φ N":"%s","WGS84 λ E":"%s"}""".formatted(id, name, lat, lon);
    }

    static String stationsPage(int totalPages, String... stations){
        return "{\"Lista stacji pomiarowych\":[" + String.join(",", stations) + "],\"totalPages\":" + totalPages + "}";
    }

    static String sensor(long id, String indicatorCode){
        return """
                {"Identyfikator stanowiska":%d,"Identyfikator stacji":0,"Wskaźnik - kod":"%s"}""".formatted(id, indicatorCode);
    }

    static String sensorsPage(int totalPages, String... sensors){
        return "{\"Lista stanowisk pomiarowych dla podanej stacji\":[" + String.join(",", sensors) + "],\"totalPages\":" + totalPages + "}";
    }
}
