package pl.bartoszsredzinski.air_quality_map.ingest;

import pl.bartoszsredzinski.air_quality_map.source.StationReading;

import java.util.List;

/**
 * Wynik filtrowania odczytów.
 *
 * @param stations         stacje, które przeszły filtr, z samymi poprawnymi odczytami (stacja bez żadnego
 *                         poprawnego odczytu zostaje z pustą listą)
 * @param rejectedStations odrzucone stacje (razem z ich odczytami)
 * @param rejectedReadings odrzucone odczyty stacji, które przeszły filtr; odczyty odrzuconych stacji
 *                         nie są tu liczone
 */
public record FilterResult(List<StationReading> stations, int rejectedStations, int rejectedReadings){
}
