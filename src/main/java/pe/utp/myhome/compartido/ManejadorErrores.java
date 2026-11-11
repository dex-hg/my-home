package pe.utp.myhome.compartido;

import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.BindException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;

@RestControllerAdvice
public class ManejadorErrores {
    @ExceptionHandler(ExcepcionOperacion.class)
    public ResponseEntity<ProblemDetail> operacion(ExcepcionOperacion excepcion) {
        return respuesta(excepcion.getEstado(), excepcion.getMessage());
    }

    @ExceptionHandler({BindException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ProblemDetail> entradaInvalida(Exception excepcion) {
        return respuesta(HttpStatus.BAD_REQUEST, "Los datos enviados no son válidos.");
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ProblemDetail> cargaGrande(MaxUploadSizeExceededException excepcion) {
        return respuesta(HttpStatus.CONTENT_TOO_LARGE, "La carga supera el límite. Selecciona archivos de hasta 3 MB cada uno.");
    }

    @ExceptionHandler(MultipartException.class)
    public ResponseEntity<ProblemDetail> cargaInvalida(MultipartException excepcion) {
        return respuesta(HttpStatus.BAD_REQUEST, "No pudimos recibir los archivos. Revisa la selección e inténtalo de nuevo.");
    }

    @ExceptionHandler({DataIntegrityViolationException.class, OptimisticLockingFailureException.class, PessimisticLockingFailureException.class})
    public ResponseEntity<ProblemDetail> conflicto(Exception excepcion) {
        return respuesta(HttpStatus.CONFLICT, "Los datos cambiaron o ya existe un registro con esos valores.");
    }

    @ExceptionHandler(DataAccessResourceFailureException.class)
    public ResponseEntity<ProblemDetail> baseNoDisponible(Exception excepcion) {
        return respuesta(HttpStatus.SERVICE_UNAVAILABLE, "La base de datos no está disponible. Intenta más tarde.");
    }

    private ResponseEntity<ProblemDetail> respuesta(HttpStatus estado, String mensaje) {
        return ResponseEntity.status(estado).body(ProblemDetail.forStatusAndDetail(estado, mensaje));
    }
}
