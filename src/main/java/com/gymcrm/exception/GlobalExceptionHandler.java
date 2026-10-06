package com.gymcrm.exception;

import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Manejo centralizado de errores para toda la API REST (Notas 15/18). Todas las respuestas de
 * error son {@link ProblemDetail} (RFC 9457/7807), con una propiedad {@code transactionId} tomada
 * del MDC para poder correlacionarlas con los logs de esa misma request.
 *
 * <p>Extiende {@link ResponseEntityExceptionHandler} en vez de manejar cada excepcion interna de
 * Spring MVC (body invalido, parametro faltante, tipo incorrecto, etc.) con un
 * {@code @ExceptionHandler} propio: la clase base ya las traduce a {@link ProblemDetail} con 400,
 * asi que alcanza con un unico punto de extension, {@link #handleExceptionInternal}, para que
 * TODAS ellas (las de la base y las nuestras) terminen llevando el mismo {@code transactionId}.
 * Solo se sobreescribe {@link #handleMethodArgumentNotValid} para enriquecer el body con el detalle
 * de que campo fallo y por que (Nota 4).</p>
 *
 * <p>El catch-all de {@link Exception} nunca devuelve {@code ex.getMessage()} al cliente: podria
 * filtrar detalles internos (SQL, rutas, nombres de clase). El detalle completo va solo al log del
 * servidor, a nivel ERROR con el stack trace.</p>
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ProblemDetail> handleAuthentication(AuthenticationException ex) {
        return respond(HttpStatus.UNAUTHORIZED, ex.getMessage());
    }

    /**
     * 429 + {@code Retry-After}: el protector de fuerza bruta bloqueo al usuario. Se usa 429 y no 401/403
     * porque la identidad ni se llego a evaluar: es el limite de intentos lo que rechaza el request, y
     * el cliente necesita saber cuanto esperar.
     */
    @ExceptionHandler(AccountLockedException.class)
    public ResponseEntity<ProblemDetail> handleAccountLocked(AccountLockedException ex) {
        log.warn("Request rechazado (429): {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(ex.retryAfterSeconds()))
                .body(ProblemDetails.of(HttpStatus.TOO_MANY_REQUESTS, ex.getMessage()));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ProblemDetail> handleAccessDenied(AccessDeniedException ex) {
        return respond(HttpStatus.FORBIDDEN, ex.getMessage());
    }

    @ExceptionHandler(EntityNotFoundException.class)
    public ResponseEntity<ProblemDetail> handleEntityNotFound(EntityNotFoundException ex) {
        return respond(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(ConflictException.class)
    public ResponseEntity<ProblemDetail> handleConflict(ConflictException ex) {
        return respond(HttpStatus.CONFLICT, ex.getMessage());
    }

    @ExceptionHandler(ValidationException.class)
    public ResponseEntity<ProblemDetail> handleValidation(ValidationException ex) {
        return respond(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ProblemDetail> handleConstraintViolation(ConstraintViolationException ex) {
        return respond(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> handleUnexpected(Exception ex) {
        log.error("Error inesperado sin mapear a un tipo especifico", ex);
        return ResponseEntity.internalServerError()
                .body(ProblemDetails.of(HttpStatus.INTERNAL_SERVER_ERROR, "Ocurrio un error inesperado"));
    }

    /** Enriquece el 400 de Bean Validation (Nota 4) con el detalle de que campo fallo. */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Validacion fallida");
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors()
                .forEach(fe -> fieldErrors.put(fe.getField(), fe.getDefaultMessage()));
        pd.setProperty("errors", fieldErrors);
        return handleExceptionInternal(ex, pd, headers, HttpStatus.BAD_REQUEST, request);
    }

    /** Punto unico donde toda respuesta de error (propia o de la clase base) recibe el transactionId. */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
            HttpStatusCode statusCode, WebRequest request) {
        if (body instanceof ProblemDetail problemDetail) {
            ProblemDetails.withTransactionId(problemDetail);
        }
        if (statusCode.is5xxServerError()) {
            log.error("Error de Spring MVC sin mapear especificamente", ex);
        } else {
            // Nunca ex.getMessage(): en errores de parseo/binding incluye fragmentos del cuerpo o
            // "rejected value", y ahi puede viajar un password. El detalle del ProblemDetail es generico.
            String detail = body instanceof ProblemDetail problemDetail ? problemDetail.getDetail() : null;
            log.warn("Request rechazado ({}): {} [{}]", statusCode.value(), detail, ex.getClass().getSimpleName());
        }
        return super.handleExceptionInternal(ex, body, headers, statusCode, request);
    }

    private ResponseEntity<ProblemDetail> respond(HttpStatus status, String message) {
        log.warn("Request rechazado ({}): {}", status.value(), message);
        return ResponseEntity.status(status).body(ProblemDetails.of(status, message));
    }
}
