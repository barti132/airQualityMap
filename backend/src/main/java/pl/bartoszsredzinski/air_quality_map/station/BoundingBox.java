package pl.bartoszsredzinski.air_quality_map.station;

import java.util.regex.Pattern;

/**
 * Prostokąt geograficzny w stopniach, w kolejności zgodnej z parametrem {@code bbox=minLon,minLat,maxLon,maxLat}
 * w API. Brzegi należą do obszaru, a prostokąt zdegenerowany do punktu lub odcinka (min równe max) jest poprawny.
 */
public record BoundingBox(double minLon, double minLat, double maxLon, double maxLat){

    private static final Pattern DECIMAL = Pattern.compile("-?\\d+(\\.\\d+)?");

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

    /**
     * Parsuje wartość parametru {@code bbox=minLon,minLat,maxLon,maxLat}: cztery liczby dziesiętne rozdzielone
     * przecinkami (spacje wokół liczb są dozwolone). Format jest ścisły: bez notacji wykładniczej, {@code NaN}
     * ani sufiksów typu {@code 1.5d}, które akceptuje {@link Double#parseDouble}.
     *
     * @throws InvalidBoundingBoxException gdy format albo wartości są niepoprawne
     */
    public static BoundingBox parse(String value){
        String[] parts = value.split(",", -1);
        if(parts.length != 4){
            throw new InvalidBoundingBoxException("bbox must be four comma-separated numbers: minLon,minLat,maxLon,maxLat");
        }

        double[] numbers = new double[4];
        for(int i = 0; i < parts.length; i++){
            String part = parts[i].strip();
            if(!DECIMAL.matcher(part).matches()){
                throw new InvalidBoundingBoxException("bbox value " + (i + 1) + " is not a decimal number");
            }
            numbers[i] = Double.parseDouble(part);
        }

        try{
            return new BoundingBox(numbers[0], numbers[1], numbers[2], numbers[3]);
        }catch(IllegalArgumentException e){
            throw new InvalidBoundingBoxException(e.getMessage());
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
