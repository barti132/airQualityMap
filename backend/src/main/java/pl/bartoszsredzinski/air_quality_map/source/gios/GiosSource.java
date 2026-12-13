package pl.bartoszsredzinski.air_quality_map.source.gios;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import pl.bartoszsredzinski.air_quality_map.measurement.Parameter;
import pl.bartoszsredzinski.air_quality_map.source.AirQualitySource;
import pl.bartoszsredzinski.air_quality_map.source.ParameterReading;
import pl.bartoszsredzinski.air_quality_map.source.SourceFetchException;
import pl.bartoszsredzinski.air_quality_map.source.StationReading;
import pl.bartoszsredzinski.air_quality_map.station.SourceType;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Adapter państwowego monitoringu GIOŚ (stacje oficjalne). Pobiera stacje, ich stanowiska (z cache'u) i
 * najnowsze godzinowe pomiary pięciu parametrów EAQI. Zapytania o pomiary idą równolegle, w liczbie
 * ograniczonej konfiguracją, bo API ma limity zapytań na minutę.
 */
class GiosSource implements AirQualitySource{

    static final String SOURCE_ID = "gios";

    // GIOŚ podaje wszystkie wyniki w µg/m³ (także CO), ale nie dołącza jednostki do odpowiedzi.
    static final String UNIT = "µg/m³";

    private static final Logger log = LoggerFactory.getLogger(GiosSource.class);

    private final GiosApiClient client;
    private final GiosSensorCache sensorCache;
    private final GiosTimeConverter timeConverter;
    private final int concurrency;
    private final int readingsPerSensor;

    GiosSource(GiosApiClient client, GiosProperties properties, Clock clock){
        this.client = client;
        this.sensorCache = new GiosSensorCache(properties.sensorCacheTtl(), clock);
        this.timeConverter = new GiosTimeConverter(clock);
        this.concurrency = properties.concurrency();
        this.readingsPerSensor = properties.readingsPerSensor();
    }

    @Override
    public String id(){
        return SOURCE_ID;
    }

    @Override
    public SourceType type(){
        return SourceType.REFERENCE;
    }

    @Override
    public List<StationReading> fetch(){
        List<GiosDto.Station> stations;
        try{
            stations = client.fetchStations();
        }catch(GiosApiException e){
            throw new SourceFetchException("GIOS station list unavailable", e);
        }

        try(ExecutorService executor = Executors.newFixedThreadPool(concurrency)){
            List<Future<StationReading>> futures = stations.stream()
                    .map(station -> executor.submit(() -> readStation(station)))
                    .toList();

            List<StationReading> result = new ArrayList<>();
            for(Future<StationReading> future : futures){
                StationReading reading = await(future);
                if(reading != null){
                    result.add(reading);
                }
            }
            return result;
        }
    }

    private static StationReading await(Future<StationReading> future){
        try{
            return future.get();
        }catch(InterruptedException e){
            Thread.currentThread()
                    .interrupt();
            throw new SourceFetchException("GIOS fetch interrupted", e);
        }catch(ExecutionException e){
            throw new SourceFetchException("GIOS fetch failed unexpectedly", e.getCause());
        }
    }

    // Zwraca null tylko dla stacji, której nie da się przedstawić (np. nieczytelne współrzędne).
    // Błąd pobierania pomiarów nie usuwa stacji z wyniku: kontrakt AirQualitySource.fetch().
    private StationReading readStation(GiosDto.Station station){
        double lat;
        double lon;
        try{
            lat = Double.parseDouble(station.lat());
            lon = Double.parseDouble(station.lon());
        }catch(RuntimeException e){
            log.warn("Skipping GIOS station {}: unreadable coordinates '{}', '{}'", station.id(), station.lat(), station.lon());
            return null;
        }

        List<ParameterReading> readings = readingsOf(station);

        try{
            return new StationReading(String.valueOf(station.id()), station.name(), lat, lon, readings);
        }catch(RuntimeException e){
            log.warn("Skipping GIOS station {}: {}", station.id(), e.getMessage());
            return null;
        }
    }

    private List<ParameterReading> readingsOf(GiosDto.Station station){
        List<GiosDto.Sensor> sensors;
        try{
            sensors = sensorCache.get(station.id(), () -> client.fetchSensors(station.id()));
        }catch(RuntimeException e){
            log.warn("No sensor list for GIOS station {}", station.id(), e);
            return List.of();
        }

        List<ParameterReading> readings = new ArrayList<>();
        for(GiosDto.Sensor sensor : sensors){
            Optional<Parameter> parameter = GiosParameterMapper.map(sensor.indicatorCode());
            if(parameter.isEmpty()){
                continue;
            }

            try{
                readings.addAll(readSensor(sensor, parameter.get()));
            }catch(RuntimeException e){
                log.warn("Skipping GIOS sensor {} of station {}", sensor.id(), station.id(), e);
            }
        }
        return readings;
    }

    private List<ParameterReading> readSensor(GiosDto.Sensor sensor, Parameter parameter){
        List<GiosDto.Measurement> measurements = client.fetchMeasurements(sensor.id(), readingsPerSensor);
        List<Instant> times = timeConverter.toInstants(measurements.stream()
                .map(GiosDto.Measurement::date)
                .toList());

        List<ParameterReading> readings = new ArrayList<>();
        for(int i = 0; i < measurements.size(); i++){
            Double value = measurements.get(i)
                    .value();
            Instant time = times.get(i);
            // Najnowsza godzina bywa jeszcze nie policzona (wartość null): pominięcie jest normalne.
            if(value == null || time == null){
                continue;
            }
            readings.add(new ParameterReading(parameter, value, UNIT, time));
        }
        return readings;
    }
}
