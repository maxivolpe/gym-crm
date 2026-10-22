package com.gymcrm.exception;

import com.gymcrm.integration.workload.WorkloadRejectedException;
import com.gymcrm.integration.workload.WorkloadTimeoutException;
import com.gymcrm.integration.workload.WorkloadUnavailableException;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.dao.TransientDataAccessResourceException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.firewall.RequestRejectedException;
import org.springframework.transaction.CannotCreateTransactionException;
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

    /**
     * 503: el aviso para trainer-workload-service NO se publico porque el broker de mensajeria no esta disponible
     * (conexion rechazada, host desconocido). Como gym-crm es estricto, la operacion se revirtio entera.
     */
    @ExceptionHandler(WorkloadUnavailableException.class)
    public ResponseEntity<ProblemDetail> handleWorkloadUnavailable(WorkloadUnavailableException ex) {
        log.warn("Operacion revertida: broker de mensajeria no disponible ({})", ex.getMessage());
        return respond(HttpStatus.SERVICE_UNAVAILABLE, "El broker de mensajeria (ActiveMQ) con el que se avisa al servicio "
                + "de horas de trainers no esta disponible. La operacion no se realizo; reintente mas tarde");
    }

    /** 504: el aviso se envio pero el broker no confirmo a tiempo. La operacion se revirtio; el resultado en la cola es incierto. */
    @ExceptionHandler(WorkloadTimeoutException.class)
    public ResponseEntity<ProblemDetail> handleWorkloadTimeout(WorkloadTimeoutException ex) {
        log.warn("Operacion revertida: el broker de mensajeria no confirmo a tiempo ({})", ex.getMessage());
        return respond(HttpStatus.GATEWAY_TIMEOUT, "El broker de mensajeria (ActiveMQ) no confirmo a tiempo el aviso "
                + "al servicio de horas de trainers. La operacion no se realizo; reintente mas tarde");
    }

    /** 502: el broker rechazo el aviso (no es una caida): credenciales de gym-crm invalidas o aviso que no se pudo armar. */
    @ExceptionHandler(WorkloadRejectedException.class)
    public ResponseEntity<ProblemDetail> handleWorkloadRejected(WorkloadRejectedException ex) {
        log.error("Operacion revertida: el broker de mensajeria rechazo el aviso ({})", ex.getMessage());
        return respond(HttpStatus.BAD_GATEWAY, "El broker de mensajeria (ActiveMQ) rechazo el aviso al servicio de "
                + "horas de trainers. La operacion no se realizo");
    }

    /**
     * 409: dos operaciones simultaneas sobre el mismo dato y esta perdio la carrera (p. ej. dos DELETE del mismo
     * trainee a la vez: uno borra y el otro encuentra la fila ya borrada), o la base rechazo el cambio por chocar con
     * una restriccion. Es previsible y el cliente puede reintentar: no es un error del servidor. El mensaje de la
     * excepcion (con nombres de tablas y filas) no se devuelve ni se loguea.
     */
    @ExceptionHandler({ConcurrencyFailureException.class, DataIntegrityViolationException.class})
    public ResponseEntity<ProblemDetail> handleConflictingChange(DataAccessException ex) {
        log.debug("Detalle del conflicto", ex);
        return respond(HttpStatus.CONFLICT,
                "La operacion choco con otro cambio simultaneo sobre el mismo dato; se puede reintentar");
    }

    /** 503: la base de datos no responde (caida, sin conexiones disponibles, consulta que vencio). Es transitorio. */
    @ExceptionHandler({DataAccessResourceFailureException.class, CannotCreateTransactionException.class,
            QueryTimeoutException.class, TransientDataAccessResourceException.class})
    public ResponseEntity<ProblemDetail> handleDatabaseUnavailable(Exception ex) {
        log.error("Base de datos no disponible: {}", ex.getClass().getSimpleName());
        return respond(HttpStatus.SERVICE_UNAVAILABLE,
                "El servicio no puede acceder a sus datos en este momento; reintente mas tarde");
    }

    /**
     * El firewall de Spring Security rechaza requests con caracteres no permitidos (saltos de linea en una
     * cabecera, secuencias raras en la ruta). Casi siempre lo corta el propio filtro, pero a veces salta recien al
     * leer las cabeceras DENTRO de Spring MVC, y sin este handler terminaria como un 500 por algo que es culpa del
     * cliente. Su mensaje incluye el valor ofensivo, asi que no se loguea ni se devuelve.
     */
    @ExceptionHandler(RequestRejectedException.class)
    public ResponseEntity<ProblemDetail> handleRequestRejected(RequestRejectedException ex) {
        return respond(HttpStatus.BAD_REQUEST, "El request contiene caracteres no permitidos");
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

    /**
     * Punto unico donde toda respuesta de error (propia o de la clase base) recibe el transactionId. Se agrega sobre la
     * respuesta que ARMA la clase base: en varios errores (metodo o tipo de contenido no soportado, parametro invalido...)
     * esa clase llega aca con el cuerpo en null y lo crea recien en su implementacion, asi que mirar solo el cuerpo
     * recibido dejaba esas respuestas sin id.
     */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
            HttpStatusCode statusCode, WebRequest request) {
        ResponseEntity<Object> response = super.handleExceptionInternal(ex, body, headers, statusCode, request);
        ProblemDetail problemDetail = response != null && response.getBody() instanceof ProblemDetail found
                ? ProblemDetails.withTransactionId(found) : null;
        if (statusCode.is5xxServerError()) {
            log.error("Error de Spring MVC sin mapear especificamente", ex);
        } else {
            // Nunca ex.getMessage(): en errores de parseo/binding incluye fragmentos del cuerpo o
            // "rejected value", y ahi puede viajar un password. El detalle del ProblemDetail es generico.
            log.warn("Request rechazado ({}): {} [{}]", statusCode.value(),
                    problemDetail == null ? null : problemDetail.getDetail(), ex.getClass().getSimpleName());
        }
        return response;
    }

    private ResponseEntity<ProblemDetail> respond(HttpStatus status, String message) {
        log.warn("Request rechazado ({}): {}", status.value(), message);
        return ResponseEntity.status(status).body(ProblemDetails.of(status, message));
    }
}
