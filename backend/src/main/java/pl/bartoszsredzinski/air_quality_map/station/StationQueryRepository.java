package pl.bartoszsredzinski.air_quality_map.station;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import pl.bartoszsredzinski.air_quality_map.measurement.Parameter;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Odczyty stacji dla mapy. Tylko zapytania, bez transakcji: jedno zapytanie SQL daje spójny odczyt bazy.
 */
@Repository
public class StationQueryRepository{

    // Ostatni pomiar każdej pary (stacja, parametr) bierzemy odczytem po indeksie unikalnym (station_id,
    // parameter, measured_at). Wariant z ROW_NUMBER() skanuje wszystkie pomiary (ok. 430 ms przy 211 tys.
    // wierszy), a ten ok. 5 ms. CROSS JOIN z listą parametrów daje wiersz także dla brakującego pomiaru
    // (kolumny z NULL), więc stacja bez pomiarów nie znika z wyniku. Lista parametrów pochodzi z enuma, a nie
    // jest wpisana na sztywno; nazwy stałych są bezpieczne do wstawienia do SQL.
    static final String FIND_ACTIVE_IN_BOUNDS = """
            WITH params(parameter) AS (VALUES %s)
            SELECT s.id, s.source_id, s.source_type, s.name, s.lat, s.lon,
                   params.parameter, m.value, m.unit, m.measured_at
            FROM station s
            CROSS JOIN params
            LEFT JOIN measurement m ON m.id = (
                SELECT m2.id FROM measurement m2
                WHERE m2.station_id = s.id AND m2.parameter = params.parameter
                ORDER BY m2.measured_at DESC LIMIT 1)
            WHERE s.active = 1
              AND s.lat BETWEEN :minLat AND :maxLat
              AND s.lon BETWEEN :minLon AND :maxLon
              AND (:sourceId IS NULL OR s.source_id = :sourceId)
            ORDER BY s.id
            """.formatted(Arrays.stream(Parameter.values())
            .map(parameter -> "('" + parameter.name() + "')")
            .collect(Collectors.joining(",")));

    private final JdbcClient jdbc;

    public StationQueryRepository(JdbcClient jdbc){
        this.jdbc = jdbc;
    }

    /**
     * Aktywne stacje w prostokącie (brzegi włącznie) z ostatnim pomiarem każdego parametru, niezależnie od jego
     * wieku. Stacje są posortowane po id, a pomiary w kolejności deklaracji {@link Parameter}.
     *
     * @param sourceId identyfikator źródła albo {@code null} dla wszystkich źródeł
     */
    public List<StationSnapshot> findActiveInBounds(BoundingBox bounds, String sourceId){
        List<Row> rows = jdbc.sql(FIND_ACTIVE_IN_BOUNDS)
                .param("minLat", bounds.minLat())
                .param("maxLat", bounds.maxLat())
                .param("minLon", bounds.minLon())
                .param("maxLon", bounds.maxLon())
                .param("sourceId", sourceId)
                .query(StationQueryRepository::mapRow)
                .list();

        // LinkedHashMap zachowuje kolejność z ORDER BY s.id.
        Map<Long, List<Row>> byStation = rows.stream()
                .collect(Collectors.groupingBy(Row::id, LinkedHashMap::new, Collectors.toList()));

        return byStation.values()
                .stream()
                .map(StationQueryRepository::toSnapshot)
                .toList();
    }

    private static StationSnapshot toSnapshot(List<Row> stationRows){
        Row first = stationRows.getFirst();
        List<StationSnapshot.Reading> readings = stationRows.stream()
                .map(Row::reading)
                .filter(Objects::nonNull)
                .sorted(Comparator.comparing(StationSnapshot.Reading::parameter))
                .toList();

        return new StationSnapshot(first.id(), first.sourceId(), first.sourceType(), first.name(), first.lat(), first.lon(), readings);
    }

    private static Row mapRow(ResultSet rs, int rowNum) throws SQLException{
        return new Row(rs.getLong("id"), rs.getString("source_id"), SourceType.valueOf(rs.getString("source_type")), rs.getString("name"), rs.getDouble("lat"),
                rs.getDouble("lon"), mapReading(rs));
    }

    // Dla brakującego pomiaru kolumny są NULL (getDouble i getLong zwróciłyby wtedy 0).
    private static StationSnapshot.Reading mapReading(ResultSet rs) throws SQLException{
        long measuredAt = rs.getLong("measured_at");
        if(rs.wasNull()){
            return null;
        }
        return new StationSnapshot.Reading(Parameter.valueOf(rs.getString("parameter")), rs.getDouble("value"), rs.getString("unit"), Instant.ofEpochSecond(measuredAt));
    }

    private record Row(long id, String sourceId, SourceType sourceType, String name, double lat, double lon, StationSnapshot.Reading reading){
    }
}
