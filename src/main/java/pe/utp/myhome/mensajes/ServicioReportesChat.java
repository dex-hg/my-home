package pe.utp.myhome.mensajes;

import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Slice;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.Validaciones;
import pe.utp.myhome.cuenta.RepositorioUsuarios;
import pe.utp.myhome.notificaciones.ServicioNotificaciones;
import pe.utp.myhome.notificaciones.TipoNotificacion;
import pe.utp.myhome.seguridad.ServicioSesion;
import pe.utp.myhome.visitas.CalendarioVisitas;

@Service
@Transactional(readOnly = true)
public class ServicioReportesChat {
    private final ServicioChat chat;
    private final RepositorioMensajesChat mensajes;
    private final RepositorioReportesChat reportes;
    private final RepositorioUsuarios usuarios;
    private final ServicioSesion sesiones;
    private final ServicioNotificaciones notificaciones;

    ServicioReportesChat(ServicioChat chat, RepositorioMensajesChat mensajes, RepositorioReportesChat reportes,
                         RepositorioUsuarios usuarios, ServicioSesion sesiones, ServicioNotificaciones notificaciones) {
        this.chat = chat;
        this.mensajes = mensajes;
        this.reportes = reportes;
        this.usuarios = usuarios;
        this.sesiones = sesiones;
        this.notificaciones = notificaciones;
    }

    @Transactional
    public void reportar(Long conversacion, Long idMensaje, String motivo) {
        Long cuenta = chat.exigirCuentaParticipante().getIdUsuario();
        chat.exigirConversacion(conversacion, cuenta);
        Validaciones.identificador(idMensaje);
        MensajeChat mensaje = mensajes.buscarBloqueado(idMensaje, conversacion)
                .orElseThrow(ExcepcionOperacion::noEncontrado);
        if (cuenta.equals(mensaje.remitente())) { throw ExcepcionOperacion.prohibido(); }
        if (reportes.existsByIdMensaje(idMensaje)) { return; }
        if (mensaje.contenido() == null) { throw ExcepcionOperacion.noEncontrado(); }
        var ahora = CalendarioVisitas.ahora();
        var reporte = reportes.save(new ReporteMensaje(mensaje, cuenta, ReporteMensaje.Motivo.leer(motivo), ahora));
        usuarios.listarAdministradores().stream().filter(administrador -> administrador.accesoDisponible(ahora))
                .forEach(administrador -> notificaciones.registrar(administrador.getIdUsuario(),
                        TipoNotificacion.REPORTE_CHAT, reporte.id(), "Un participante reportó un mensaje de una conversación."));
    }

    @Transactional
    public void resolver(Long idReporte, boolean retirar) {
        Long moderador = sesiones.exigirRol("ADMIN").getIdUsuario();
        Validaciones.identificador(idReporte);
        ReporteMensaje reporte = reportes.buscarBloqueado(idReporte).orElseThrow(ExcepcionOperacion::noEncontrado);
        var decision = retirar ? ReporteMensaje.Estado.RETIRADO : ReporteMensaje.Estado.DESESTIMADO;
        if (reporte.estado() == decision) { return; }
        if (reporte.estado() != ReporteMensaje.Estado.PENDIENTE) {
            throw ExcepcionOperacion.conflicto("La Mesa ya resolvió este reporte.");
        }
        if (retirar) {
            mensajes.findById(reporte.mensaje()).orElseThrow(ExcepcionOperacion::noEncontrado).retirar();
        }
        reporte.resolver(decision, moderador, CalendarioVisitas.ahora());
    }

    public Slice<?> historialPropio(int pagina) {
        Validaciones.numero(pagina, 1, 1_000_000, "página");
        return reportes.historial(chat.exigirCuentaParticipante().getIdUsuario(), PageRequest.of(pagina - 1, 20));
    }

    public long contarPendientes() {
        sesiones.exigirRol("ADMIN");
        return reportes.countByEstado(ReporteMensaje.Estado.PENDIENTE);
    }

    public Slice<?> moderacion(boolean resueltos, int pagina) {
        sesiones.exigirRol("ADMIN");
        Validaciones.numero(pagina, 1, 1_000_000, "página");
        return reportes.listarMesa(resueltos, PageRequest.of(pagina - 1, 15));
    }

    public Object expediente(Long idReporte) {
        sesiones.exigirRol("ADMIN");
        Validaciones.identificador(idReporte);
        return reportes.buscarExpediente(idReporte).orElseThrow(ExcepcionOperacion::noEncontrado);
    }

    public List<?> motivos() { return List.of(ReporteMensaje.Motivo.values()); }

    public static String rutaMesa(Long idReporte) {
        return "/?vista=admin&seccion=reportes-chat" + (idReporte == null ? "" : "&reporte=" + idReporte);
    }
}
