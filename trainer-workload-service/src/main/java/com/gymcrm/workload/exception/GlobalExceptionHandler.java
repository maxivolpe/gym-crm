package com.gymcrm.workload.exception;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.dao.TransientDataAccessResourceException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.firewall.RequestRejectedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Traduce cada error a una respuesta {@link ProblemDetail} (RFC 9457) con el codigo HTTP que corresponde y el
 * {@code transactionId} del request, para que el cliente nunca reciba un 500 por algo previsible y pueda
 * reportar el id para que se siga la operacion en los logs. La clase base ya convierte los errores propios de
 * Spring MVC (JSON mal formado, accion desconocida, tipo de dato incorrecto, parametro de ruta invalido,
 * metodo no soportado...) en su 4xx; aca se agregan los del dominio.
 *
 * <p>Los mensajes que viajan al cliente son fijos o los de nuestras propias excepciones: nunca el mensaje de una
 * excepcion de la base de datos o de una libreria, que podria filtrar nombres de tablas o fragmentos del cuerpo
 * recibido (que ademas podria contener un token).</p>
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(TrainerWorkloadNotFoundException.class)
    public ResponseEntity<ProblemDetail> handleNotFound(TrainerWorkloadNotFoundException ex) {
        return respond(HttpStatus.NOT_FOUND, ex.getMessage());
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

    /** 503: la base de datos no responde (sin conexiones disponibles, consulta que vencio). Es transitorio. */
    @ExceptionHandler({DataAccessResourceFailureException.class, CannotCreateTransactionException.class,
            QueryTimeoutException.class, TransientDataAccessResourceException.class})
    public ResponseEntity<ProblemDetail> handleDatabaseUnavailable(Exception ex) {
        log.error("Base de datos no disponible: {}", ex.getClass().getSimpleName());
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .header(HttpHeaders.RETRY_AFTER, "1")
                .body(ProblemDetails.of(HttpStatus.SERVICE_UNAVAILABLE,
                        "El servicio no puede acceder a sus datos en este momento; reintente mas tarde"));
    }

    /** Ultima red: un error que no previmos. El detalle completo queda en el log, no en la respuesta. */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> handleUnexpected(Exception ex) {
        log.error("Error inesperado sin mapear a un tipo especifico", ex);
        return ResponseEntity.internalServerError()
                .body(ProblemDetails.of(HttpStatus.INTERNAL_SERVER_ERROR, "Ocurrio un error inesperado"));
    }

    /**
     * Punto unico donde toda respuesta de error de Spring MVC (la de la clase base o la nuestra) recibe el transactionId.
     * Se agrega sobre la respuesta que ARMA la clase base: en varios errores (parametro de ruta invalido, metodo o tipo de
     * contenido no soportado...) esa clase llega aca con el cuerpo en null y lo crea recien en su implementacion, asi que
     * mirar solo el cuerpo recibido dejaba esas respuestas sin id.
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
            // Nunca ex.getMessage(): en errores de parseo incluye fragmentos del cuerpo recibido.
            log.warn("Request rechazado ({}): {} [{}]", statusCode.value(),
                    problemDetail == null ? null : problemDetail.getDetail(), ex.getClass().getSimpleName());
        }
        return response;
    }

    private ResponseEntity<ProblemDetail> respond(HttpStatus status, String detail) {
        log.warn("Request rechazado ({}): {}", status.value(), detail);
        return ResponseEntity.status(status).body(ProblemDetails.of(status, detail));
    }
}
