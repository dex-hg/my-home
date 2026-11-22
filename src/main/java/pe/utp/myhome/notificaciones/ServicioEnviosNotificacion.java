package pe.utp.myhome.notificaciones;

import java.time.Clock;
import java.time.OffsetDateTime;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import pe.utp.myhome.catalogo.ServicioBusquedas;
import pe.utp.myhome.correo.CorreoTransaccional;
import pe.utp.myhome.correo.PlantillasCorreo;
import pe.utp.myhome.cuenta.RepositorioUsuarios;
import static pe.utp.myhome.notificaciones.EnvioNotificacion.Estado.*;

@Service
class ServicioEnviosNotificacion {
    private final RepositorioEnviosNotificacion envios;
    private final RepositorioNotificaciones avisos;
    private final RepositorioUsuarios usuarios;
    private final PlantillasAvisos plantillas;
    private final Clock reloj;
    private final ServicioBusquedas busquedas;

    record Tarea(Long id, int intento, CorreoTransaccional.Envio mensaje) { }

    ServicioEnviosNotificacion(RepositorioEnviosNotificacion envios, RepositorioNotificaciones avisos,
                               RepositorioUsuarios usuarios, PlantillasAvisos plantillas, @Qualifier("relojCorreo") Clock reloj,
                               ServicioBusquedas busquedas) {
        this.envios = envios;
        this.avisos = avisos;
        this.usuarios = usuarios;
        this.plantillas = plantillas;
        this.reloj = reloj;
        this.busquedas = busquedas;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    void registrar(Notificacion aviso, String detalleCorreo) {
        usuarios.findById(aviso.getIdDestinatario()).filter(aviso.getTipo()::autorizaCorreo)
                .ifPresent(cuenta -> envios.save(new EnvioNotificacion(aviso, cuenta, detalleCorreo)));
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
        if (usuarios.findById(aviso.getIdDestinatario())
                .filter(cuenta -> envio.autorizado(cuenta, aviso.getTipo()) && (aviso.getTipo() != TipoNotificacion.COINCIDENCIA_BUSQUEDA
                        || cuenta.accesoDisponible(ahora) && busquedas.coincideConAlerta(aviso.getIdDestinatario(), aviso.getIdReferencia())))
                .isEmpty()) {
            envio.resolver(OMITIDO);
            return null;
        }
        var mensaje = envio.mensajeFijado();
        if (mensaje == null) {
            boolean legado = envio.intentos() > 0;
            mensaje = legado ? plantillas.legado(aviso, envio) : plantillas.preparar(aviso, envio);
            envio.fijarMensaje(legado ? 0 : PlantillasCorreo.VERSION, mensaje);
        }
        envio.tomar(ahora);
        return new Tarea(envio.id(), envio.intentos(), mensaje);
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
