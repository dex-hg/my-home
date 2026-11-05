package pe.utp.myhome.compartido;

import org.springframework.http.HttpStatus;

public class ExcepcionOperacion extends RuntimeException {
    private final HttpStatus estado;

    public ExcepcionOperacion(HttpStatus estado, String mensaje) {
        super(mensaje);
        this.estado = estado;
    }

    public HttpStatus getEstado() { return estado; }

    public static ExcepcionOperacion datosInvalidos(String mensaje) {
        return new ExcepcionOperacion(HttpStatus.BAD_REQUEST, mensaje);
    }

    public static ExcepcionOperacion prohibido() {
        return new ExcepcionOperacion(HttpStatus.FORBIDDEN, "No tienes permiso para esta operación.");
    }

    public static ExcepcionOperacion noEncontrado() {
        return new ExcepcionOperacion(HttpStatus.NOT_FOUND, "No se encontró el recurso solicitado.");
    }

    public static ExcepcionOperacion conflicto(String mensaje) {
        return new ExcepcionOperacion(HttpStatus.CONFLICT, mensaje);
    }
}
