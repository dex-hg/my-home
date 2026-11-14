package pe.utp.myhome.notificaciones;

import java.time.Clock;
import java.time.OffsetDateTime;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import pe.utp.myhome.correo.CorreoTransaccional;
import pe.utp.myhome.cuenta.RepositorioUsuarios;
import pe.utp.myhome.cuenta.Usuario;
import static pe.utp.myhome.notificaciones.EnvioNotificacion.Estado.*;

@Service
class ServicioEnviosNotificacion {
    private final RepositorioEnviosNotificacion envios;
    private final RepositorioNotificaciones avisos;
    private final RepositorioUsuarios usuarios;
    private final Clock reloj;

    record Tarea(Long id, int intento, String clave, String destino, String asunto) { }

    ServicioEnviosNotificacion(RepositorioEnviosNotificacion envios, RepositorioNotificaciones avisos,
                               RepositorioUsuarios usuarios, @Qualifier("relojCorreo") Clock reloj) {
        this.envios = envios;
        this.avisos = avisos;
        this.usuarios = usuarios;
        this.reloj = reloj;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    void registrar(Notificacion aviso) {
        usuarios.findById(aviso.getIdDestinatario()).filter(Usuario::isCorreoVerificado)
                .filter(cuenta -> "ACTIVO".equals(cuenta.getEstadoCuenta()) && aviso.getTipo().categoriaCorreo().habilitada(cuenta))
                .ifPresent(cuenta -> envios.save(new EnvioNotificacion(aviso, cuenta)));
    }

    @Transactional
    Tarea tomar() {
        OffsetDateTime ahora = OffsetDateTime.now(reloj);
        var envio = envios.tomarSiguiente(ahora).orElse(null);
        if (envio == null) { return null; }
        if (envio.vencio(ahora) || envio.alcanzoLimite()) {
            envio.resolver(FALLIDO);
            return null;
        }
        var aviso = avisos.findById(envio.id()).orElseThrow();
        if (usuarios.findById(aviso.getIdDestinatario()).filter(cuenta -> envio.autorizado(cuenta, aviso.getTipo())).isEmpty()) {
            envio.resolver(OMITIDO);
            return null;
        }
        envio.tomar(ahora);
        return new Tarea(envio.id(), envio.intentos(), envio.clave(), envio.destino(), aviso.getTitulo());
    }

    @Transactional
    void terminar(Tarea tarea, CorreoTransaccional.Resultado resultado) {
        envios.buscarBloqueado(tarea.id()).filter(envio -> envio.estado() == PENDIENTE && envio.intentos() == tarea.intento())
                .ifPresent(envio -> {
                    if (resultado == CorreoTransaccional.Resultado.ENVIADO) { envio.resolver(ENVIADO); }
                    else if (resultado == CorreoTransaccional.Resultado.RECHAZADO || envio.alcanzoLimite()) { envio.resolver(FALLIDO); }
                    else { envio.reintentar(OffsetDateTime.now(reloj)); }
                });
    }
}
