package pl.bartoszsredzinski.air_quality_map.source.gios;

class GiosApiException extends RuntimeException{

    GiosApiException(String message, Throwable cause){
        super(message, cause);
    }
}
