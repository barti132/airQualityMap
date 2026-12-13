package pl.bartoszsredzinski.air_quality_map.source.gios;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * Modele odpowiedzi API GIOŚ v1 (JSON-LD). Nazwy pól są polskie i zawierają spacje, a współrzędne
 * stacji przychodzą jako napisy. Pola spoza tych list są ignorowane.
 */
final class GiosDto{

    private GiosDto(){
    }

    /** Strona wyników z listą elementów i liczbą wszystkich stron. */
    interface Page<T>{

        List<T> items();

        int totalPages();
    }

    record StationsPage(@JsonProperty("Lista stacji pomiarowych") List<Station> stations,
                        @JsonProperty("totalPages") int totalPages) implements Page<Station>{

        @Override
        public List<Station> items(){
            return stations;
        }
    }

    record Station(@JsonProperty("Identyfikator stacji") long id, @JsonProperty("Nazwa stacji") String name,
                   @JsonProperty("WGS84 φ N") String lat, @JsonProperty("WGS84 λ E") String lon){
    }

    record SensorsPage(@JsonProperty("Lista stanowisk pomiarowych dla podanej stacji") List<Sensor> sensors,
                       @JsonProperty("totalPages") int totalPages) implements Page<Sensor>{

        @Override
        public List<Sensor> items(){
            return sensors;
        }
    }

    record Sensor(@JsonProperty("Identyfikator stanowiska") long id, @JsonProperty("Wskaźnik - kod") String indicatorCode){
    }

    /** Wartość bywa {@code null}: najnowsza godzina często nie jest jeszcze policzona. */
    record Measurement(@JsonProperty("Data") String date, @JsonProperty("Wartość") Double value){
    }

    record DataPage(@JsonProperty("Lista danych pomiarowych") List<Measurement> measurements,
                    @JsonProperty("totalPages") int totalPages) implements Page<Measurement>{

        @Override
        public List<Measurement> items(){
            return measurements;
        }
    }
}
