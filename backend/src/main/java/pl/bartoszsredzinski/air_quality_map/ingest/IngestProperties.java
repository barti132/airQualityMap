package pl.bartoszsredzinski.air_quality_map.ingest;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;
import pl.bartoszsredzinski.air_quality_map.measurement.Parameter;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/**
 * Progi odrzucania oczywistych błędów danych przed zapisem ({@code aqm.ingest.*}). To odcięcie awarii
 * czujników i błędnych współrzędnych, a nie ocena jakości powietrza. Wartości domyślne są zdefiniowane
 * tutaj, w jednym miejscu. Harmonogram ({@code scheduler-enabled}, {@code interval}, {@code initial-delay})
 * jest w {@code application.yaml} i czyta go {@link IngestScheduler}.
 *
 * @param bounds    prostokąt, w którym muszą leżeć stacje (aplikacja dotyczy tylko Polski)
 * @param maxValues górny próg stężenia na parametr w µg/m³; podane wartości nadpisują domyślne,
 *                  pozostałe parametry zachowują domyślny próg
 */
@Validated
@ConfigurationProperties("aqm.ingest")
public record IngestProperties(@DefaultValue @Valid Bounds bounds, @DefaultValue Map<Parameter, Double> maxValues){

    private static final Map<Parameter, Double> DEFAULT_MAX_VALUES = defaultMaxValues();

    public IngestProperties{
        Map<Parameter, Double> merged = new EnumMap<>(Parameter.class);
        merged.putAll(DEFAULT_MAX_VALUES);
        if(maxValues != null){
            merged.putAll(maxValues);
        }
        maxValues = Collections.unmodifiableMap(merged);
    }

    /**
     * Przybliżone ekstrema Polski z zapasem. Stacja poza prostokątem jest odrzucana; to nie jest granica
     * kraju (prostokąt obejmuje też kawałki sąsiednich państw), tylko ochrona przed błędnymi współrzędnymi.
     */
    public record Bounds(@DefaultValue("48.9") @DecimalMin("-90") @DecimalMax("90") double minLat,
                         @DefaultValue("55.0") @DecimalMin("-90") @DecimalMax("90") double maxLat,
                         @DefaultValue("14.0") @DecimalMin("-180") @DecimalMax("180") double minLon,
                         @DefaultValue("24.3") @DecimalMin("-180") @DecimalMax("180") double maxLon){

        @AssertTrue(message = "minLat must be below maxLat and minLon must be below maxLon")
        boolean isOrdered(){
            return minLat < maxLat && minLon < maxLon;
        }

        /** Brzegi prostokąta należą do obszaru. */
        public boolean contains(double lat, double lon){
            return lat >= minLat && lat <= maxLat && lon >= minLon && lon <= maxLon;
        }
    }

    @AssertTrue(message = "maxValues must be positive and finite")
    boolean isMaxValuesPositive(){
        return maxValues.values()
                .stream()
                .allMatch(value -> value != null && Double.isFinite(value) && value > 0);
    }

    // Progi z dużym zapasem ponad wartości spotykane w smogu: odcinają tylko awarie sprzętu.
    private static Map<Parameter, Double> defaultMaxValues(){
        Map<Parameter, Double> defaults = new EnumMap<>(Parameter.class);
        defaults.put(Parameter.PM25, 1000.0);
        defaults.put(Parameter.PM10, 2000.0);
        defaults.put(Parameter.NO2, 1000.0);
        defaults.put(Parameter.O3, 1000.0);
        defaults.put(Parameter.SO2, 2000.0);

        // Nowy parametr bez progu ma wywalić aplikację przy starcie, a nie przejść bez filtra.
        for(Parameter parameter : Parameter.values()){
            if(!defaults.containsKey(parameter)){
                throw new IllegalStateException("No default max value for " + parameter);
            }
        }
        return defaults;
    }
}
