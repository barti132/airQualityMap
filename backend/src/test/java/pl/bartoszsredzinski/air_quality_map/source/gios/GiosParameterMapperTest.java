package pl.bartoszsredzinski.air_quality_map.source.gios;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import pl.bartoszsredzinski.air_quality_map.measurement.Parameter;

import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class GiosParameterMapperTest{

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource({"PM2.5, PM25", "PM10, PM10", "NO2, NO2", "O3, O3", "SO2, SO2"})
    void mapsEaqiIndicators(String code, Parameter expected){
        assertThat(GiosParameterMapper.map(code)).contains(expected);
    }

    // Pozostałe wskaźniki GIOŚ (D-010) nie są zapisywane, a ich stanowiska nie są nawet odpytywane.
    @ParameterizedTest
    @ValueSource(strings = {"NO", "NOx", "CO", "C6H6", "Hg(TGM)", "As(PM10)", "BaP(PM10)", "toluen", "pm10", "PM2,5"})
    void ignoresIndicatorsOutsideEaqi(String code){
        assertThat(GiosParameterMapper.map(code)).isEmpty();
    }

    @ParameterizedTest
    @NullAndEmptySource
    void ignoresMissingCode(String code){
        assertThat(GiosParameterMapper.map(code)).isEmpty();
    }

    // Gdy ktoś doda nową stałą do Parameter, ten test przypomni o decyzji, jak ją mapować dla GIOŚ.
    @Test
    void everyParameterIsReachableFromSomeGiosCode(){
        List<String> codes = List.of("PM2.5", "PM10", "NO2", "O3", "SO2");

        Set<Parameter> mapped = codes.stream()
                .map(GiosParameterMapper::map)
                .map(Optional::orElseThrow)
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(Parameter.class)));

        assertThat(mapped).isEqualTo(EnumSet.allOf(Parameter.class));
    }
}
