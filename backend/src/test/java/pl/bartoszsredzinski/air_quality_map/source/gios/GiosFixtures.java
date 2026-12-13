package pl.bartoszsredzinski.air_quality_map.source.gios;

import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

/**
 * Odpowiedzi prawdziwego API GIOŚ zapisane w {@code src/test/resources/gios} (przycięte do kilku
 * stacji). Pliki są zapisane tak, jak zwróciło je API: nie edytuj ich w IDE, bo formatowanie lub
 * przypadkowy znak psuje JSON (już się to zdarzyło).
 */
final class GiosFixtures{

    private GiosFixtures(){
    }

    static String read(String name){
        try{
            return new ClassPathResource("gios/" + name).getContentAsString(StandardCharsets.UTF_8);
        }catch(IOException e){
            throw new UncheckedIOException("Cannot read fixture " + name, e);
        }
    }
}
