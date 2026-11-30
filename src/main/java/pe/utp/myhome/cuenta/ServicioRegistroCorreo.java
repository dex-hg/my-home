package pe.utp.myhome.cuenta;

import java.io.Serial;
import java.io.Serializable;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.cuenta.ServicioCuenta.AltaPreparada;
import pe.utp.myhome.cuenta.ServicioVerificacionesCorreo.CodigoInvalido;
import pe.utp.myhome.cuenta.ServicioVerificacionesCorreo.Emision;
import pe.utp.myhome.seguridad.LimiteAcceso;

@Service
class ServicioRegistroCorreo {
    private static final Duration PAUSA_ENVIO = Duration.ofMinutes(1);
    private final ServicioCuenta cuentas;
    private final ServicioInvitaciones invitaciones;
    private final ServicioVerificacionesCorreo verificaciones;
    private final CodigosCorreo codigos;
    private final LimiteAcceso limite;
    private final Clock reloj;

    ServicioRegistroCorreo(ServicioCuenta cuentas, ServicioInvitaciones invitaciones,
                           ServicioVerificacionesCorreo verificaciones, CodigosCorreo codigos,
                           LimiteAcceso limite, @Qualifier("relojCorreo") Clock reloj) {
        this.cuentas = cuentas;
        this.invitaciones = invitaciones;
        this.verificaciones = verificaciones;
        this.codigos = codigos;
        this.limite = limite;
        this.reloj = reloj;
    }

    Pendiente preparar(DatosRegistro datos, String regreso) {
        verificaciones.exigirDisponible();
        var alta = cuentas.prepararRegistro(datos);
        return new Pendiente(alta, regreso, null, cuentas.consultarNombre(alta), ahora());
    }

    Pendiente prepararInvitacion(String token, String dni, String contrasena, String confirmacion) {
        verificaciones.exigirDisponible();
        var alta = invitaciones.prepararActivacion(token, dni, contrasena, confirmacion);
        return new Pendiente(alta, null, token, null, ahora());
    }

    Emision emitir(Pendiente pendiente) {
        verificaciones.exigirDisponible();
        OffsetDateTime ahora = ahora();
        if (!pendiente.vigente(ahora)) { throw verificaciones.sinIntento(); }
        String destino = pendiente.datos.correo();
        if (ahora.isBefore(pendiente.reenviarDesde)
                || (pendiente.huella == null && !limite.permitir("registro-inicio:" + destino, 1, PAUSA_ENVIO))) {
            throw new ExcepcionOperacion(HttpStatus.TOO_MANY_REQUESTS, "Espera un minuto antes de solicitar otro código.");
        }
        if (!limite.permitir("registro-envios:" + destino, 6, Duration.ofMinutes(20))) {
            throw new ExcepcionOperacion(HttpStatus.TOO_MANY_REQUESTS, "Ya enviamos varios códigos. Vuelve a intentarlo en unos minutos.");
        }
        String codigo = codigos.generarDistinto(pendiente.id, pendiente.huella);
        pendiente.huella = codigos.huella(pendiente.id, codigo);
        pendiente.reenviarDesde = ahora.plus(PAUSA_ENVIO);
        OffsetDateTime caducidad = ahora.plusMinutes(10);
        pendiente.caducaEn = caducidad.isAfter(pendiente.limiteEn) ? pendiente.limiteEn : caducidad;
        return new Emision(pendiente.id, destino, VerificacionCorreo.Finalidad.ALTA_CUENTA,
                codigo, "codigo/" + UUID.randomUUID(), pendiente.caducaEn);
    }

    Usuario confirmar(Pendiente pendiente, String codigo) {
        if (!codigos.disponible()) {
            throw new ExcepcionOperacion(HttpStatus.SERVICE_UNAVAILABLE, "La verificación no está disponible. Intenta más tarde.");
        }
        OffsetDateTime ahora = ahora();
        if (!pendiente.vigente(ahora)) { throw verificaciones.sinIntento(); }
        if (!pendiente.caducaEn.isAfter(ahora)) { throw new CodigoInvalido("El código venció. Solicita uno nuevo.", false); }
        if (!codigos.coincide(pendiente.id, pendiente.huella, codigo)) {
            boolean terminado = --pendiente.intentos == 0;
            throw new CodigoInvalido(terminado ? "Agotaste los intentos. Vuelve a iniciar el registro."
                    : "El código no es correcto.", terminado);
        }
        if (pendiente.esInvitacion()) {
            String nombre = cuentas.consultarNombre(pendiente.datos);
            return invitaciones.activar(pendiente.tokenInvitacion(), pendiente.datos, nombre, ahora());
        }
        return cuentas.crearVerificada(pendiente.datos, pendiente.nombreVerificado, ahora);
    }

    boolean vigente(Pendiente pendiente) { return pendiente.vigente(ahora()); }

    private OffsetDateTime ahora() { return OffsetDateTime.now(reloj); }

    static final class Pendiente implements Serializable {
        @Serial private static final long serialVersionUID = 1L;
        private final UUID id = UUID.randomUUID();
        private final AltaPreparada datos;
        private final String regreso;
        private final String tokenInvitacion;
        private final String nombreVerificado;
        private final OffsetDateTime limiteEn;
        private OffsetDateTime caducaEn;
        private OffsetDateTime reenviarDesde;
        private String huella;
        private int intentos = 5;

        private Pendiente(AltaPreparada datos, String regreso, String tokenInvitacion, String nombreVerificado, OffsetDateTime ahora) {
            this.datos = datos;
            this.regreso = regreso;
            this.tokenInvitacion = tokenInvitacion;
            this.nombreVerificado = nombreVerificado;
            limiteEn = ahora.plusMinutes(20);
            reenviarDesde = ahora;
        }

        private boolean vigente(OffsetDateTime ahora) {
            return intentos > 0 && limiteEn.isAfter(ahora) && (esInvitacion() || nombreVerificado != null);
        }
        boolean esInvitacion() { return tokenInvitacion != null; }
        String correo() { return datos.correo(); }
        String dni() { return datos.dni(); }
        String rol() { return datos.rol(); }
        String regreso() { return regreso; }
        String tokenInvitacion() { return tokenInvitacion; }
    }
}
