package pl.bartoszsredzinski.air_quality_map.source.gios;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.retry.RetryException;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

class GiosApiClient{

    private static final Logger log = LoggerFactory.getLogger(GiosApiClient.class);

    /** Kod błędu, którym API odpowiada na pytanie o bieżące pomiary ze stanowiska manualnego (HTTP 400). */
    static final String MANUAL_SENSOR_ERROR_CODE = "API-ERR-100003";

    private static final int SENSORS_PAGE_SIZE = 200;

    private final RestClient restClient;
    private final RetryTemplate retryTemplate;
    private final int stationPageSize;
    private final GiosManualSensors manualSensors;

    GiosApiClient(RestClient restClient, RetryTemplate retryTemplate, int stationPageSize, GiosManualSensors manualSensors){
        this.restClient = restClient;
        this.retryTemplate = retryTemplate;
        this.stationPageSize = stationPageSize;
        this.manualSensors = manualSensors;
    }

    List<GiosDto.Station> fetchStations(){
        return fetchAllPages("station list", "/station/findAll", stationPageSize, GiosDto.StationsPage.class);
    }

    List<GiosDto.Sensor> fetchSensors(long stationId){
        return fetchAllPages("sensors of station " + stationId, "/station/sensors/" + stationId, SENSORS_PAGE_SIZE,
                GiosDto.SensorsPage.class);
    }

    List<GiosDto.Measurement> fetchMeasurements(long sensorId, int size){
        if(manualSensors.contains(sensorId)){
            return List.of();
        }

        try{
            GiosDto.DataPage page = call("measurements of sensor " + sensorId, () -> restClient.get()
                    .uri("/data/getData/{sensorId}?size={size}", sensorId, size)
                    .retrieve()
                    .body(GiosDto.DataPage.class));

            return page == null || page.measurements() == null ? List.of() : page.measurements();
        }catch(GiosApiException e){
            if(isManualSensorError(e)){
                log.debug("Sensor {} is manual, no current measurements; not asking again until the memory expires", sensorId);
                manualSensors.add(sensorId);
                return List.of();
            }
            throw e;
        }
    }

    private <T> List<T> fetchAllPages(String what, String path, int pageSize, Class<? extends GiosDto.Page<T>> pageType){
        List<T> all = new ArrayList<>();
        int page = 0;
        int totalPages;

        do{
            int current = page;
            GiosDto.Page<T> result = call(what + " (page " + current + ")", () -> restClient.get()
                    .uri(path + "?page={page}&size={size}", current, pageSize)
                    .retrieve()
                    .body(pageType));

            if(result == null || result.items() == null){
                throw new GiosApiException("GIOS returned an empty body for " + what, null);
            }
            all.addAll(result.items());
            totalPages = result.totalPages();
            page++;
        }while(page < totalPages);

        return all;
    }

    private <R> R call(String what, Supplier<R> request){
        try{
            return retryTemplate.execute(request::get);
        }catch(RetryException e){
            throw new GiosApiException("GIOS request failed: " + what, e.getCause());
        }
    }

    private static boolean isManualSensorError(GiosApiException exception){
        return exception.getCause() instanceof HttpClientErrorException.BadRequest badRequest && badRequest.getResponseBodyAsString()
                .contains(MANUAL_SENSOR_ERROR_CODE);
    }
}
