package pl.bartoszsredzinski.air_quality_map.index;

import org.springframework.stereotype.Component;
import pl.bartoszsredzinski.air_quality_map.measurement.Parameter;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Przelicza stężenia na poziomy EAQI. Jedno miejsce z regułami indeksu: poziom parametru to pierwsze pasmo,
 * którego górna granica jest nie mniejsza od wartości (granica należy do niższego pasma, bez zaokrąglania),
 * a poziom stacji to najgorszy z poziomów jej parametrów. Czysta logika bez dostępu do bazy.
 */
@Component
public class AirQualityIndexCalculator{

    private static final EaqiLevel[] LEVELS = EaqiLevel.values();

    private final Map<Parameter, List<Double>> thresholds;

    public AirQualityIndexCalculator(IndexProperties properties){
        this.thresholds = properties.thresholds();
    }

    /**
     * @param value stężenie w µg/m³ (wartości ujemne i zero to {@link EaqiLevel#GOOD})
     * @throws IllegalArgumentException dla wartości, która nie jest liczbą skończoną
     */
    public EaqiLevel level(Parameter parameter, double value){
        if(!Double.isFinite(value)){
            throw new IllegalArgumentException("value must be finite: " + value);
        }

        List<Double> limits = thresholds.get(parameter);
        for(int band = 0; band < limits.size(); band++){
            if(value <= limits.get(band)){
                return LEVELS[band];
            }
        }
        return EaqiLevel.EXTREMELY_POOR;
    }

    /** Najgorszy poziom spośród podanych stężeń; dla pustej mapy brak poziomu. */
    public Optional<EaqiLevel> overall(Map<Parameter, Double> concentrations){
        return concentrations.entrySet()
                .stream()
                .map(entry -> level(entry.getKey(), entry.getValue()))
                .max(Comparator.naturalOrder());
    }

    /**
     * Czy zestaw parametrów wystarcza do pełnego indeksu: PM2.5 lub PM10 oraz NO2. EEA wymaga dla stacji tła
     * także O3, ale typu stacji nie mamy w modelu, więc stosujemy łagodniejszą z reguł (stacje komunikacyjne).
     */
    public boolean isComplete(Set<Parameter> parameters){
        return (parameters.contains(Parameter.PM25) || parameters.contains(Parameter.PM10)) && parameters.contains(Parameter.NO2);
    }
}
