package pl.bartoszsredzinski.air_quality_map.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import pl.bartoszsredzinski.air_quality_map.station.InvalidBoundingBoxException;

/**
 * Jednolity format błędów API: {@link ProblemDetail} ({@code application/problem+json}). Standardowe błędy
 * Spring MVC (brak parametru, zła metoda, walidacja, brak zasobu) obsługuje klasa bazowa. Advice jest globalny,
 * bo błędy dopasowania ścieżki i metody (404, 405) powstają, zanim wybrany zostanie jakikolwiek kontroler, więc
 * selektor po adnotacji kontrolera by ich nie obejmował.
 */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler{

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(InvalidBoundingBoxException.class)
    ProblemDetail handleInvalidBoundingBox(InvalidBoundingBoxException exception){
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, exception.getMessage());
        problem.setTitle("Invalid bounding box");
        return problem;
    }

    // Szczegóły błędu trafiają tylko do logu, klient dostaje ogólny komunikat.
    @ExceptionHandler(Exception.class)
    ProblemDetail handleUnexpected(Exception exception){
        log.error("Unhandled exception in the API", exception);

        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "Unexpected error");
        problem.setTitle("Internal server error");
        return problem;
    }
}
