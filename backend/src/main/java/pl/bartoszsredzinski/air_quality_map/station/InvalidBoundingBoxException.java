package pl.bartoszsredzinski.air_quality_map.station;

/**
 * Parametr {@code bbox} z żądania nie jest poprawnym prostokątem. Komunikat jest przeznaczony dla klienta API,
 * więc nie zawiera wartości podanej w żądaniu.
 */
public class InvalidBoundingBoxException extends RuntimeException{

    public InvalidBoundingBoxException(String message){
        super(message);
    }
}
