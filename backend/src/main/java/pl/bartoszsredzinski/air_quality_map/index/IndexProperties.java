package pl.bartoszsredzinski.air_quality_map.index;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;
import pl.bartoszsredzinski.air_quality_map.measurement.Parameter;

import java.time.Duration;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Konfiguracja indeksu jakości powietrza ({@code aqm.index.*}). Progi EAQI są w {@code application.yaml},
 * a nie w kodzie, żeby oficjalna tabela była widoczna w konfiguracji, a jej brak lub błąd wywalał start.
 *
 * @param thresholds    górne granice pięciu pierwszych pasm (good, fair, moderate, poor, very poor) w µg/m³
 *                      dla każdego parametru; wartość większa od ostatniej granicy to {@link EaqiLevel#EXTREMELY_POOR}
 * @param maxReadingAge maksymalny wiek pomiaru, który nadal liczy się do indeksu (stacje podają dane co godzinę,
 *                      ale z opóźnieniem)
 */
@Validated
@ConfigurationProperties("aqm.index")
public record IndexProperties(@DefaultValue Map<Parameter, List<Double>> thresholds, @DefaultValue("3h") @NotNull Duration maxReadingAge){

    /** Liczba górnych granic: każdy poziom poza ostatnim ma jedną. */
    static final int BAND_LIMITS = EaqiLevel.values().length - 1;

    public IndexProperties{
        Map<Parameter, List<Double>> copy = new EnumMap<>(Parameter.class);
        if(thresholds != null){
            thresholds.forEach((parameter, limits) -> copy.put(parameter, limits == null ? List.of() : List.copyOf(limits)));
        }
        thresholds = Collections.unmodifiableMap(copy);
    }

    @AssertTrue(message = "thresholds must define five positive, strictly increasing upper limits for every parameter")
    boolean isThresholdsValid(){
        for(Parameter parameter : Parameter.values()){
            if(!isValid(thresholds.get(parameter))){
                return false;
            }
        }
        return true;
    }

    @AssertTrue(message = "maxReadingAge must be positive")
    boolean isMaxReadingAgePositive(){
        return maxReadingAge != null && !maxReadingAge.isZero() && !maxReadingAge.isNegative();
    }

    // Start od zera wymusza wartości dodatnie, a porównanie z poprzednią ścisły wzrost.
    private static boolean isValid(List<Double> limits){
        if(limits == null || limits.size() != BAND_LIMITS){
            return false;
        }
        double previous = 0;
        for(double limit : limits){
            if(!Double.isFinite(limit) || limit <= previous){
                return false;
            }
            previous = limit;
        }
        return true;
    }
}
