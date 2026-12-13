package pl.bartoszsredzinski.air_quality_map.station;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class StationRepository{

    private final JdbcClient jdbc;

    public StationRepository(JdbcClient jdbc){
        this.jdbc = jdbc;
    }

    public long upsert(String sourceId, String externalId, String name, double lat, double lon, SourceType sourceType){
        return jdbc.sql("""
                        INSERT INTO station (source_id, external_id, name, lat, lon, source_type)
                        VALUES (:sourceId, :externalId, :name, :lat, :lon, :sourceType)
                        ON CONFLICT (source_id, external_id) DO UPDATE SET
                            name = excluded.name,
                            lat = excluded.lat,
                            lon = excluded.lon,
                            source_type = excluded.source_type,
                            active = 1
                        RETURNING id
                        """)
                .param("sourceId", sourceId)
                .param("externalId", externalId)
                .param("name", name)
                .param("lat", lat)
                .param("lon", lon)
                .param("sourceType", sourceType.name())
                .query(Long.class)
                .single();
    }

    public int deactivateAll(String sourceId){
        return jdbc.sql("UPDATE station SET active = 0 WHERE source_id = :sourceId")
                .param("sourceId", sourceId)
                .update();
    }
}
