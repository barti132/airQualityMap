package pl.bartoszsredzinski.air_quality_map.index;

/**
 * Poziom europejskiego indeksu jakości powietrza (EAQI), od najlepszego do najgorszego. Kolejność stałych
 * ma znaczenie: {@link #ordinal()} oznacza dotkliwość, więc poziomy porównuje się naturalnym porządkiem
 * enuma, a stała liczba progów to liczba poziomów minus jeden (ostatni poziom nie ma górnej granicy).
 * Nazwy stałych trafiają do API, więc ich nie zmieniamy.
 */
public enum EaqiLevel{
    GOOD, FAIR, MODERATE, POOR, VERY_POOR, EXTREMELY_POOR
}
