package pl.bartoszsredzinski.air_quality_map.index;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class EaqiLevelTest{

    // Kolejność oznacza dotkliwość; kalkulator mapuje pasma na poziomy po indeksie.
    @Test
    void levelsGoFromTheBestToTheWorst(){
        assertThat(EaqiLevel.values()).containsExactly(EaqiLevel.GOOD, EaqiLevel.FAIR, EaqiLevel.MODERATE, EaqiLevel.POOR, EaqiLevel.VERY_POOR, EaqiLevel.EXTREMELY_POOR);
    }

    // Nazwy trafiają do API.
    @Test
    void namesAreStable(){
        assertThat(EaqiLevel.values()).extracting(EaqiLevel::name)
                .containsExactly("GOOD", "FAIR", "MODERATE", "POOR", "VERY_POOR", "EXTREMELY_POOR");
    }
}
