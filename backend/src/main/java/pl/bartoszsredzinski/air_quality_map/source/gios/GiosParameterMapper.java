package pl.bartoszsredzinski.air_quality_map.source.gios;

import pl.bartoszsredzinski.air_quality_map.measurement.Parameter;

import java.util.Map;
import java.util.Optional;

/**
 * Tłumaczy kody wskaźników GIOŚ ({@code "Wskaźnik - kod"}) na {@link Parameter}. Kody spoza zakresu
 * EAQI (NO, NOx, CO, C6H6, metale, węglowodory) są pomijane.
 */
final class GiosParameterMapper{

    private static final Map<String, Parameter> BY_CODE = Map.of(
            "PM2.5", Parameter.PM25,
            "PM10", Parameter.PM10,
            "NO2", Parameter.NO2,
            "O3", Parameter.O3,
            "SO2", Parameter.SO2);

    private GiosParameterMapper(){
    }

    static Optional<Parameter> map(String code){
        if(code == null){
            return Optional.empty();
        }

        return Optional.ofNullable(BY_CODE.get(code));
    }
}
