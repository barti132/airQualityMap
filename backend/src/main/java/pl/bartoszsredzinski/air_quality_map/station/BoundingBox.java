package pl.bartoszsredzinski.air_quality_map.station;

/**
 * Prostokąt geograficzny w stopniach, w kolejności zgodnej z parametrem {@code bbox=minLon,minLat,maxLon,maxLat}
 * w API. Brzegi należą do obszaru, a prostokąt zdegenerowany do punktu lub odcinka (min równe max) jest poprawny.
 */
public record BoundingBox(double minLon, double minLat, double maxLon, double maxLat){

    public BoundingBox{
        requireLatitude("minLat", minLat);
        requireLatitude("maxLat", maxLat);
        requireLongitude("minLon", minLon);
        requireLongitude("maxLon", maxLon);

        if(minLat > maxLat){
            throw new IllegalArgumentException("minLat must not exceed maxLat: " + minLat + " > " + maxLat);
        }
        if(minLon > maxLon){
            throw new IllegalArgumentException("minLon must not exceed maxLon: " + minLon + " > " + maxLon);
        }
    }

    private static void requireLatitude(String name, double value){
        if(!Double.isFinite(value) || value < -90 || value > 90){
            throw new IllegalArgumentException(name + " must be between -90 and 90: " + value);
        }
    }

    private static void requireLongitude(String name, double value){
        if(!Double.isFinite(value) || value < -180 || value > 180){
            throw new IllegalArgumentException(name + " must be between -180 and 180: " + value);
        }
    }
}
