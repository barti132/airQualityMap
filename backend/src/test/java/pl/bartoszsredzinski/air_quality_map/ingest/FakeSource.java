package pl.bartoszsredzinski.air_quality_map.ingest;

import pl.bartoszsredzinski.air_quality_map.measurement.Parameter;
import pl.bartoszsredzinski.air_quality_map.source.AirQualitySource;
import pl.bartoszsredzinski.air_quality_map.source.ParameterReading;
import pl.bartoszsredzinski.air_quality_map.source.StationReading;
import pl.bartoszsredzinski.air_quality_map.station.SourceType;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/** Źródło sterowane z testu: zwraca zadane stacje, rzuca zadany wyjątek albo wykonuje dowolny kod. */
final class FakeSource implements AirQualitySource{

    private final String id;
    private final SourceType type;
    private final AtomicInteger fetches = new AtomicInteger();
    private volatile Supplier<List<StationReading>> behaviour = List::of;

    FakeSource(String id, SourceType type){
        this.id = id;
        this.type = type;
    }

    FakeSource serves(StationReading... stations){
        List<StationReading> served = List.of(stations);
        this.behaviour = () -> served;
        return this;
    }

    FakeSource throwing(RuntimeException exception){
        this.behaviour = () -> {
            throw exception;
        };
        return this;
    }

    FakeSource behaving(Supplier<List<StationReading>> behaviour){
        this.behaviour = behaviour;
        return this;
    }

    int fetchCount(){
        return fetches.get();
    }

    @Override
    public String id(){
        return id;
    }

    @Override
    public SourceType type(){
        return type;
    }

    @Override
    public List<StationReading> fetch(){
        fetches.incrementAndGet();
        return behaviour.get();
    }

    static ParameterReading reading(Parameter parameter, double value, Instant measuredAt){
        return new ParameterReading(parameter, value, "µg/m³", measuredAt);
    }

    static StationReading station(String externalId, double lat, double lon, ParameterReading... readings){
        return new StationReading(externalId, "Station " + externalId, lat, lon, List.of(readings));
    }
}
