package pl.bartoszsredzinski.air_quality_map.station;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class BoundingBoxTest{

    @Test
    void keepsTheValuesInTheOrderOfTheApiParameter(){
        BoundingBox box = new BoundingBox(14.0, 49.0, 24.3, 55.0);

        assertThat(box.minLon()).isEqualTo(14.0);
        assertThat(box.minLat()).isEqualTo(49.0);
        assertThat(box.maxLon()).isEqualTo(24.3);
        assertThat(box.maxLat()).isEqualTo(55.0);
    }

    @Test
    void acceptsADegenerateBox(){
        assertThat(new BoundingBox(20.0, 50.0, 20.0, 50.0)).isNotNull();
    }

    @Test
    void acceptsTheWholeWorld(){
        assertThat(new BoundingBox(-180.0, -90.0, 180.0, 90.0)).isNotNull();
    }

    @Test
    void parsesFourDecimalNumbersInTheOrderOfTheApiParameter(){
        assertThat(BoundingBox.parse("14.0,49.0,24.3,55.0")).isEqualTo(new BoundingBox(14.0, 49.0, 24.3, 55.0));
    }

    @Test
    void parsesIntegersAndNegativeNumbers(){
        assertThat(BoundingBox.parse("-10,-20,30,40")).isEqualTo(new BoundingBox(-10.0, -20.0, 30.0, 40.0));
    }

    @Test
    void ignoresSpacesAroundNumbers(){
        assertThat(BoundingBox.parse(" 14 , 49 ,24.3, 55 ")).isEqualTo(new BoundingBox(14.0, 49.0, 24.3, 55.0));
    }

    @ParameterizedTest(name = "\"{0}\" is rejected")
    @ValueSource(strings = {"", "abc", "14,49,24", "14,49,24,55,1", "14,49,24,55,", "14;49;24;55"})
    void rejectsAWrongNumberOfValues(String value){
        assertThatExceptionOfType(InvalidBoundingBoxException.class).isThrownBy(() -> BoundingBox.parse(value))
                .withMessageContaining("four comma-separated numbers");
    }

    // Format jest ściślejszy niż Double.parseDouble, który przyjmuje m.in. NaN, 1e1, 0x10 i 1.5d.
    @ParameterizedTest(name = "\"{0}\" is rejected")
    @CsvSource(delimiter = '|', value = {"a,49,24,55|value 1", "14,x,24,55|value 2", "14,49,,55|value 3", ",49,24,55|value 1", "14,49,24,1e1|value 4", "NaN,49,24,55|value 1", "14,Infinity,24,55|value 2",
            "14,49,24,55d|value 4", "+14,49,24,55|value 1", ".5,49,24,55|value 1", "5.,49,24,55|value 1", "0x10,49,24,55|value 1", "14,49,24,- 5|value 4"})
    void rejectsValuesThatAreNotPlainDecimals(String value, String expectedInMessage){
        assertThatExceptionOfType(InvalidBoundingBoxException.class).isThrownBy(() -> BoundingBox.parse(value))
                .withMessageContaining(expectedInMessage)
                .withMessageContaining("not a decimal number");
    }

    @ParameterizedTest(name = "\"{0}\" is rejected")
    @CsvSource(delimiter = '|', value = {"14,49,24,95|maxLat must be between", "14,-95,24,55|minLat must be between", "-190,49,24,55|minLon must be between", "14,49,190,55|maxLon must be between",
            "14,56,24,55|minLat must not exceed maxLat", "25,49,24,55|minLon must not exceed maxLon"})
    void rejectsValuesOutOfRangeOrInTheWrongOrder(String value, String expectedInMessage){
        assertThatExceptionOfType(InvalidBoundingBoxException.class).isThrownBy(() -> BoundingBox.parse(value))
                .withMessageContaining(expectedInMessage);
    }

    @Test
    void errorMessageDoesNotEchoTheInput(){
        assertThatExceptionOfType(InvalidBoundingBoxException.class).isThrownBy(() -> BoundingBox.parse("secret,49,24,55"))
                .satisfies(exception -> assertThat(exception.getMessage()).doesNotContain("secret"));
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({"minLon is not a number, NaN, 49, 24, 55, minLon", "minLat is not a number, 14, NaN, 24, 55, minLat", "maxLon is not a number, 14, 49, NaN, 55, maxLon",
            "maxLat is not a number, 14, 49, 24, NaN, maxLat", "minLat below -90, 14, -90.1, 24, 55, minLat", "maxLat above 90, 14, 49, 24, 90.1, maxLat",
            "minLon below -180, -180.1, 49, 24, 55, minLon", "maxLon above 180, 14, 49, 180.1, 55, maxLon", "minLat above maxLat, 14, 56, 24, 55, minLat",
            "minLon above maxLon, 25, 49, 24, 55, minLon"})
    void rejectsInvalidBox(String description, double minLon, double minLat, double maxLon, double maxLat, String expectedInMessage){
        assertThatIllegalArgumentException().isThrownBy(() -> new BoundingBox(minLon, minLat, maxLon, maxLat))
                .withMessageContaining(expectedInMessage);
    }
}
