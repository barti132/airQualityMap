package pl.bartoszsredzinski.air_quality_map.measurement;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.Arrays;
import java.util.List;

@Repository
public class MeasurementRepository{

    private static final String UPSERT = """
            INSERT INTO measurement (station_id, parameter, value, unit, measured_at, fetched_at)
            VALUES (?, ?, ?, ?, ?, ?)
            ON CONFLICT (station_id, parameter, measured_at) DO UPDATE SET
                value = excluded.value,
                unit = excluded.unit,
                fetched_at = excluded.fetched_at
            """;

    private final JdbcTemplate jdbc;

    public MeasurementRepository(JdbcTemplate jdbc){
        this.jdbc = jdbc;
    }

    public int upsertAll(List<MeasurementRow> rows){
        if(rows.isEmpty()){
            return 0;
        }
        List<Object[]> args = rows.stream()
                .map(row -> new Object[]{row.stationId(), row.parameter().name(), row.value(), row.unit(), row.measuredAt().getEpochSecond(), row.fetchedAt().getEpochSecond()})
                .toList();
        return Arrays.stream(jdbc.batchUpdate(UPSERT, args))
                .sum();
    }
}
