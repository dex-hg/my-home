package pe.utp.myhome.cuenta;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.Validaciones;
import pe.utp.myhome.notificaciones.ServicioNotificaciones;
import pe.utp.myhome.notificaciones.TipoNotificacion;

@Service
class ServicioRestablecimiento {
    static final int MINUTOS_VIGENCIA = 30;
    private final RepositorioUsuarios usuarios;
    private final RepositorioRestablecimientos enlaces;
    private final PasswordEncoder codificador;
    private final ServicioNotificaciones avisos;
    private final Clock reloj;

    record Emision(Long id, String destino, String token, OffsetDateTime venceEn) {
        @Override public String toString() { return "Emision[contenido protegido]"; }
    }

    ServicioRestablecimiento(RepositorioUsuarios usuarios, RepositorioRestablecimientos enlaces, PasswordEncoder codificador,
                             ServicioNotificaciones avisos, @Qualifier("relojCorreo") Clock reloj) {
        this.usuarios = usuarios;
        this.enlaces = enlaces;
        this.codificador = codificador;
        this.avisos = avisos;
        this.reloj = reloj;
    }

    @Transactional
    Emision emitir(String correo) {
        var cuenta = usuarios.buscarBloqueadoPorCorreo(correo).orElse(null);
        OffsetDateTime ahora = ahora();
        if (cuenta == null || !cuenta.isCorreoVerificado() || !cuenta.accesoDisponible(ahora)) { return null; }
        String token = TokensAcceso.generar();
        OffsetDateTime vence = ahora.plusMinutes(MINUTOS_VIGENCIA);
        // La cuenta se bloquea antes de sustituir el enlace, igual que al consumirlo.
        enlaces.borrarDeCuenta(cuenta.getIdUsuario());
        var enlace = enlaces.save(new RestablecimientoContrasena(cuenta, TokensAcceso.huella(token), vence));
        return new Emision(enlace.identificador(), correo, token, vence);
    }

    @Transactional(readOnly = true)
    Long abrir(String token) {
        if (!TokensAcceso.formatoValido(token)) { return null; }
        return enlaces.buscarPorHuella(TokensAcceso.huella(token)).filter(this::vigente).map(RestablecimientoContrasena::identificador)
                .orElse(null);
    }

    @Transactional(readOnly = true)
    boolean disponible(Long identificador) {
        return identificador != null && enlaces.findById(identificador).filter(this::vigente).isPresent();
    }

    @Transactional
    boolean confirmar(Long identificador, String nueva, String confirmacion) {
        if (identificador == null) { return false; }
        var cuenta = enlaces.buscarCuenta(identificador).flatMap(usuarios::buscarBloqueado).orElse(null);
        if (cuenta == null) { return false; }
        var enlace = enlaces.findById(identificador).orElse(null);
        if (enlace == null || !enlace.vigentePara(cuenta, ahora())) { return false; }

        String clave = Validaciones.contrasena(nueva);
        Validaciones.confirmarContrasena(clave, confirmacion);
        if (codificador.matches(clave, cuenta.getContrasenaHash())) {
            throw ExcepcionOperacion.datosInvalidos("Elige una contraseña diferente de la actual.");
        }
        String codificada = codificador.encode(clave);
        OffsetDateTime momento = ahora();
        if (!enlace.vigentePara(cuenta, momento)) { return false; }
        cuenta.actualizarContrasena(codificada);
        enlace.usar(momento);
        avisos.registrar(cuenta.getIdUsuario(), TipoNotificacion.CONTRASENA_RESTABLECIDA, identificador,
                "Se restableció tu contraseña y se cerraron tus sesiones anteriores.");
        return true;
    }

    @Transactional
    void depurarVencidos() { enlaces.borrarVencidos(ahora()); }

    private boolean vigente(RestablecimientoContrasena enlace) {
        return usuarios.findById(enlace.cuenta()).filter(cuenta -> enlace.vigentePara(cuenta, ahora())).isPresent();
    }

    private OffsetDateTime ahora() { return OffsetDateTime.now(reloj).truncatedTo(ChronoUnit.MICROS); }
}
