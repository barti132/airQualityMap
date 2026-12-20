package pl.bartoszsredzinski.air_quality_map.station;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;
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
