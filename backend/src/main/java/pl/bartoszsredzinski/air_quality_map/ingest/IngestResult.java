package pl.bartoszsredzinski.air_quality_map.ingest;

/**
 * Wynik jednego cyklu pobierania ze źródła.
 *
 * @param sourceId         identyfikator źródła
 * @param status           {@link Status#FAILED}: baza została bez zmian
 * @param stations         zapisane stacje
 * @param readings         zapisane pomiary
 * @param rejectedStations stacje odrzucone przez filtr
 * @param rejectedReadings odczyty odrzucone przez filtr
 */
public record IngestResult(String sourceId, Status status, int stations, int readings, int rejectedStations, int rejectedReadings){

    public enum Status{
        SUCCESS, FAILED
    }

    static IngestResult failed(String sourceId){
        return new IngestResult(sourceId, Status.FAILED, 0, 0, 0, 0);
    }
}
