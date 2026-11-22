package pe.utp.myhome.cuenta;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.correo.CorreoTransaccional;
import pe.utp.myhome.seguridad.LimiteAcceso;

@Service
class ServicioVerificacionesCorreo {
    private final RepositorioVerificacionesCorreo verificaciones;
    private final CodigosCorreo codigos;
    private final CorreoTransaccional correo;
    private final LimiteAcceso limite;
    private final Clock reloj;

    ServicioVerificacionesCorreo(RepositorioVerificacionesCorreo verificaciones, CodigosCorreo codigos,
                                  CorreoTransaccional correo, LimiteAcceso limite, @Qualifier("relojCorreo") Clock reloj) {
        this.verificaciones = verificaciones;
        this.codigos = codigos;
        this.correo = correo;
        this.limite = limite;
        this.reloj = reloj;
    }

    record Emision(UUID id, String destino, VerificacionCorreo.Finalidad finalidad, String codigo, String envio,
                   OffsetDateTime caducaEn) {
        @Override public String toString() { return "Emision[contenido protegido]"; }
    }

    static class CodigoInvalido extends ExcepcionOperacion {
        private final boolean terminado;
        CodigoInvalido(String mensaje, boolean terminado) {
            super(HttpStatus.BAD_REQUEST, mensaje);
            this.terminado = terminado;
        }
        boolean terminado() { return terminado; }
    }

    boolean disponible() { return correo.disponible() && codigos.disponible(); }

    @Transactional(propagation = Propagation.MANDATORY)
    Emision iniciar(Usuario usuario, UUID anterior, VerificacionCorreo.Finalidad finalidad, String destino, String objetivo) {
        return iniciar(usuario, anterior, finalidad, destino, objetivo, false);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    Emision iniciarIngreso(Usuario usuario, UUID anterior) {
        return iniciar(usuario, anterior, VerificacionCorreo.Finalidad.INGRESO, usuario.getCorreo(), null, true);
    }

    private Emision iniciar(Usuario usuario, UUID anterior, VerificacionCorreo.Finalidad finalidad, String destino,
                            String objetivo, boolean conservar) {
        exigirDisponible();
        if (conservar && anterior != null && consultar(anterior, usuario) != null) { return null; }
        limite.comprobar("enviar-codigo:" + usuario.getIdUsuario());
        OffsetDateTime ahora = ahora();
        if (anterior != null) {
            verificaciones.buscarBloqueada(anterior).filter(fila -> fila.cuenta().equals(usuario.getIdUsuario()))
                    .ifPresent(fila -> {
                        if (!fila.puedeReenviar(ahora)) { throw esperar(); }
                        verificaciones.delete(fila);
                    });
        }
        verificaciones.borrarVencidas(usuario.getIdUsuario(), ahora);
        var intento = new VerificacionCorreo(UUID.randomUUID(), usuario, finalidad, destino, objetivo, ahora);
        Emision emision = emitir(intento, ahora);
        verificaciones.save(intento);
        return emision;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    Emision reenviar(UUID id, Usuario usuario, VerificacionCorreo.Finalidad finalidad) {
        exigirDisponible();
        var intento = cargar(id, usuario, finalidad);
        OffsetDateTime ahora = ahora();
        if (!intento.puedeReenviar(ahora)) { throw esperar(); }
        limite.comprobar("enviar-codigo:" + usuario.getIdUsuario());
        return emitir(intento, ahora);
    }

    @Transactional(propagation = Propagation.MANDATORY, noRollbackFor = CodigoInvalido.class)
    VerificacionCorreo consumir(UUID id, Usuario usuario, VerificacionCorreo.Finalidad finalidad, String codigo, String objetivo) {
        if (!codigos.disponible()) {
            throw new ExcepcionOperacion(HttpStatus.SERVICE_UNAVAILABLE, "La verificación no está disponible. Intenta más tarde.");
        }
        limite.comprobar("comprobar-codigo:" + usuario.getIdUsuario());
        var intento = cargar(id, usuario, finalidad);
        if (!Objects.equals(objetivo, intento.objetivo())) { throw sinIntento(); }
        if (!intento.codigoVigente(ahora())) {
            throw new CodigoInvalido("El código venció. Solicita uno nuevo.", false);
        }
        if (!codigos.coincide(intento, codigo)) {
            boolean terminado = intento.descontarIntento() == 0;
            throw new CodigoInvalido(terminado ? "Agotaste los intentos. Vuelve a iniciar el proceso." : "El código no es correcto.", terminado);
        }
        verificaciones.delete(intento);
        return intento;
    }

    VerificacionCorreo consultar(UUID id, Usuario usuario) {
        return id == null ? null : verificaciones.findById(id).filter(intento -> intento.correspondeA(usuario, intento.finalidad())
                && intento.vigente(ahora())).orElse(null);
    }

    Long cuenta(UUID id) { return verificaciones.buscarCuenta(id).orElseThrow(this::sinIntento); }

    CodigoInvalido sinIntento() { return new CodigoInvalido("Esta verificación ya no está disponible. Vuelve a iniciar el proceso.", true); }

    private VerificacionCorreo cargar(UUID id, Usuario usuario, VerificacionCorreo.Finalidad finalidad) {
        if (id == null) { throw sinIntento(); }
        return verificaciones.buscarBloqueada(id).filter(intento -> intento.correspondeA(usuario, finalidad)
                && intento.vigente(ahora())).orElseThrow(this::sinIntento);
    }

    private Emision emitir(VerificacionCorreo intento, OffsetDateTime ahora) {
        String codigo;
        do { codigo = codigos.generar(); } while (codigos.coincide(intento, codigo));
        String huella = codigos.huella(intento.id(), codigo);
        intento.emitir(huella, ahora);
        return new Emision(intento.id(), intento.destino(), intento.finalidad(), codigo, "codigo/" + UUID.randomUUID(), intento.caducaEn());
    }

    private OffsetDateTime ahora() { return OffsetDateTime.now(reloj); }

    private void exigirDisponible() {
        if (!disponible()) {
            throw new ExcepcionOperacion(HttpStatus.SERVICE_UNAVAILABLE, "El envío de códigos no está disponible. Intenta más tarde.");
        }
    }

    private ExcepcionOperacion esperar() {
        return new ExcepcionOperacion(HttpStatus.TOO_MANY_REQUESTS, "Espera un minuto antes de solicitar otro código.");
    }
}
