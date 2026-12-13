package pl.bartoszsredzinski.air_quality_map.source.gios;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

/**
 * Zamienia etykiety czasu GIOŚ ({@code "2026-12-02 20:00:00"}, czas lokalny bez strefy) na {@link Instant}.
 * <p>
 * Etykieta jest przenoszona bez przesuwania o godzinę: {@code measured_at} to czas z API.
 * <p>
 * Jesienią godzina 02:00 występuje w czasie lokalnym dwa razy, a API nie podaje przesunięcia. Dane
 * przychodzą od najnowszych, więc dla niejednoznacznej etykiety wybieramy najpóźniejszy moment, który nie
 * jest późniejszy od poprzednio ustalonego (a dla pierwszej etykiety od zegara): pierwsze wystąpienie to
 * czas zimowy, drugie letni. Wiosną etykiety z luki (02:00-03:00) nie istnieją i są pomijane.
 */
class GiosTimeConverter{

    private static final Logger log = LoggerFactory.getLogger(GiosTimeConverter.class);
    private static final ZoneId ZONE = ZoneId.of("Europe/Warsaw");
    private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final Clock clock;

    GiosTimeConverter(Clock clock){
        this.clock = clock;
    }

    /**
     * @param labelsNewestFirst etykiety jednej serii pomiarów, od najnowszej
     * @return lista tej samej długości; {@code null} w miejscu etykiety, której nie da się przeliczyć
     */
    List<Instant> toInstants(List<String> labelsNewestFirst){
        List<Instant> result = new ArrayList<>(labelsNewestFirst.size());
        Instant upperBound = clock.instant();

        for(String label : labelsNewestFirst){
            Instant instant = convert(label, upperBound);
            result.add(instant);
            if(instant != null){
                upperBound = instant.minusSeconds(1);
            }
        }

        return result;
    }

    private Instant convert(String label, Instant upperBound){
        if(label == null){
            return null;
        }

        LocalDateTime local;
        try{
            local = LocalDateTime.parse(label, FORMAT);
        }catch(DateTimeParseException e){
            log.warn("Unparseable GIOS time label '{}'", label);
            return null;
        }

        List<ZoneOffset> offsets = ZONE.getRules()
                .getValidOffsets(local);
        if(offsets.isEmpty()){
            log.warn("GIOS time label '{}' falls into a daylight saving gap, skipping", label);
            return null;
        }

        Instant best = null;
        Instant earliest = null;
        for(ZoneOffset offset : offsets){
            Instant candidate = local.toInstant(offset);
            if(earliest == null || candidate.isBefore(earliest)){
                earliest = candidate;
            }
            if(!candidate.isAfter(upperBound) && (best == null || candidate.isAfter(best))){
                best = candidate;
            }
        }

        // Etykieta nieco "z przyszłości" względem naszego zegara (rozjazd zegarów): bierzemy najwcześniejszy moment.
        return best != null ? best : earliest;
    }
}
