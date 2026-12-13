package pl.bartoszsredzinski.air_quality_map.source.gios;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class GiosTimeConverterTest{

    private static GiosTimeConverter converterAt(String nowUtc){
        return new GiosTimeConverter(Clock.fixed(Instant.parse(nowUtc), ZoneOffset.UTC));
    }

    private static List<Instant> instants(String... isoInstants){
        List<Instant> result = new ArrayList<>();
        for(String iso : isoInstants){
            result.add(iso == null ? null : Instant.parse(iso));
        }
        return result;
    }

    @Test
    void winterLabelIsUtcPlusOne(){
        GiosTimeConverter converter = converterAt("2026-12-03T00:00:00Z");

        assertThat(converter.toInstants(List.of("2026-12-02 20:00:00"))).isEqualTo(instants("2026-12-02T19:00:00Z"));
    }

    @Test
    void summerLabelIsUtcPlusTwo(){
        GiosTimeConverter converter = converterAt("2026-07-02T00:00:00Z");

        assertThat(converter.toInstants(List.of("2026-07-01 20:00:00"))).isEqualTo(instants("2026-07-01T18:00:00Z"));
    }

    @Test
    void keepsOrderAndSizeOfTheSeries(){
        GiosTimeConverter converter = converterAt("2026-12-03T00:00:00Z");

        List<Instant> result = converter.toInstants(List.of("2026-12-02 23:00:00", "2026-12-02 22:00:00", "2026-12-02 21:00:00"));

        assertThat(result).isEqualTo(instants("2026-12-02T22:00:00Z", "2026-12-02T21:00:00Z", "2026-12-02T20:00:00Z"));
    }

    @Test
    void emptySeriesGivesEmptyResult(){
        assertThat(converterAt("2026-12-03T00:00:00Z").toInstants(List.of())).isEmpty();
    }

    // Zmiana czasu 25.10.2026 o 03:00 CEST: godzina 02:00 wystąpiła dwa razy (najpierw letnia, potem zimowa).
    // Dane są od najnowszych, więc pierwsze 02:00 to czas zimowy (UTC+1), a drugie letni (UTC+2).
    @Test
    void resolvesRepeatedHourAfterTheAutumnTimeChange(){
        GiosTimeConverter converter = converterAt("2026-10-25T02:30:00Z");

        List<Instant> result = converter.toInstants(List.of("2026-10-25 03:00:00", "2026-10-25 02:00:00", "2026-10-25 02:00:00", "2026-10-25 01:00:00"));

        assertThat(result).isEqualTo(instants("2026-10-25T02:00:00Z", "2026-10-25T01:00:00Z", "2026-10-25T00:00:00Z", "2026-10-24T23:00:00Z"));
        assertThat(result).doesNotHaveDuplicates();
    }

    // Zegar pokazuje 02:30 czasu letniego: zimowego 02:00 jeszcze nie było, więc etykieta oznacza czas letni.
    @Test
    void picksSummerOffsetWhenWinterOccurrenceIsStillInTheFuture(){
        GiosTimeConverter converter = converterAt("2026-10-25T00:30:00Z");

        assertThat(converter.toInstants(List.of("2026-10-25 02:00:00"))).isEqualTo(instants("2026-10-25T00:00:00Z"));
    }

    // 29.03.2026 o 02:00 CET zegary przeskoczyły na 03:00 CEST, więc etykiety 02:xx nie istnieją.
    @Test
    void skipsLabelsFromTheSpringGap(){
        GiosTimeConverter converter = converterAt("2026-03-29T10:00:00Z");

        List<Instant> result = converter.toInstants(List.of("2026-03-29 03:00:00", "2026-03-29 02:30:00", "2026-03-29 01:00:00"));

        assertThat(result).isEqualTo(instants("2026-03-29T01:00:00Z", null, "2026-03-29T00:00:00Z"));
    }

    @Test
    void returnsNullForUnparseableAndMissingLabelsButKeepsTheRest(){
        GiosTimeConverter converter = converterAt("2026-12-03T00:00:00Z");

        List<Instant> result = converter.toInstants(Arrays.asList("2026-12-02 22:00:00", "not a date", null, "2026-12-02 20:00:00"));

        assertThat(result).isEqualTo(instants("2026-12-02T21:00:00Z", null, null, "2026-12-02T19:00:00Z"));
    }

    // Rozjazd zegarów: etykieta o kilka sekund "z przyszłości" nie może zostać odrzucona.
    @Test
    void acceptsLabelSlightlyAheadOfTheClock(){
        GiosTimeConverter converter = converterAt("2026-12-02T21:59:30Z");

        assertThat(converter.toInstants(List.of("2026-12-02 23:00:00"))).isEqualTo(instants("2026-12-02T22:00:00Z"));
    }
}
