package pl.bartoszsredzinski.air_quality_map.source.gios;

import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

import java.util.HashMap;
import java.util.Map;

/**
 * Buduje {@link GiosProperties} tym samym mechanizmem co aplikacja (Binder), więc testy widzą też
 * wartości domyślne z {@code @DefaultValue}.
 */
final class GiosTestProperties{

    private static final String PREFIX = "aqm.sources.gios";

    private GiosTestProperties(){
    }

    /**
     * Jak {@link #bind}, ale z krótkim ponawianiem (1 powtórka, 10 ms) i read timeoutem 1 s, żeby testy
     * błędów nie trwały długo. Podane {@code overrides} mają pierwszeństwo.
     */
    static GiosProperties bindFast(String baseUrl, String... overrides){
        String[] defaults = {"retry.max-retries", "1", "retry.initial-delay", "10ms", "read-timeout", "1s"};
        String[] merged = new String[defaults.length + overrides.length];
        System.arraycopy(defaults, 0, merged, 0, defaults.length);
        System.arraycopy(overrides, 0, merged, defaults.length, overrides.length);

        return bind(baseUrl, merged);
    }

    /**
     * @param overrides pary klucz i wartość względem prefiksu {@code aqm.sources.gios},
     *                  np. {@code "retry.max-retries", "2"}
     */
    static GiosProperties bind(String baseUrl, String... overrides){
        Map<String, String> values = new HashMap<>();
        values.put(PREFIX + ".base-url", baseUrl);
        for(int i = 0; i < overrides.length; i += 2){
            values.put(PREFIX + "." + overrides[i], overrides[i + 1]);
        }

        return new Binder(new MapConfigurationPropertySource(values)).bind(PREFIX, Bindable.of(GiosProperties.class))
                .get();
    }
}
