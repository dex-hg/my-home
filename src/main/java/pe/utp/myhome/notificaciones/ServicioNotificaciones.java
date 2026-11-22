package pe.utp.myhome.notificaciones;

import java.util.Collection;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.Validaciones;
import pe.utp.myhome.seguridad.ServicioSesion;
import pe.utp.myhome.visitas.CalendarioVisitas;

@Service
public class ServicioNotificaciones {
    private static final int TAMANO_PAGINA = 20;
    private final RepositorioNotificaciones notificaciones;
    private final ServicioSesion sesiones;
    private final ServicioEnviosNotificacion envios;

    ServicioNotificaciones(RepositorioNotificaciones notificaciones, ServicioSesion sesiones, ServicioEnviosNotificacion envios) {
        this.notificaciones = notificaciones;
        this.sesiones = sesiones;
        this.envios = envios;
    }

    /** El aviso y el hecho que lo origina se confirman o revierten juntos. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void registrar(Long destinatario, TipoNotificacion tipo, Long referencia, String contenido) {
        registrar(destinatario, tipo, referencia, null, contenido);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void registrar(Long destinatario, TipoNotificacion tipo, Long referencia, Long inmueble, String contenido) {
        registrar(destinatario, tipo, referencia, inmueble, contenido, null);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void registrar(Long destinatario, TipoNotificacion tipo, Long referencia, Long inmueble,
                          String contenido, String detalleCorreo) {
        Validaciones.identificador(destinatario);
        Validaciones.identificador(referencia);
        if (tipo == null) { throw ExcepcionOperacion.datosInvalidos("El tipo de notificación no es válido."); }
        if (tipo.esRevisionDeAnuncio() != (inmueble != null)) {
            throw ExcepcionOperacion.datosInvalidos("La referencia del aviso no coincide con su tipo.");
        }
        if (inmueble != null) { Validaciones.identificador(inmueble); }
        String texto = Validaciones.texto(contenido, 1, 500, "notificación");
        String detalle = detalleCorreo == null || detalleCorreo.isBlank() ? null
                : Validaciones.texto(detalleCorreo, 1, 160, "detalle del correo");
        if (!notificaciones.existeEvento(destinatario, tipo, referencia)) {
            var aviso = notificaciones.save(new Notificacion(destinatario, tipo, referencia, inmueble, texto, CalendarioVisitas.ahora()));
            envios.registrar(aviso, detalle);
        }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void atenderPropuesta(Long referencia) {
        atenderPropuesta(sesiones.exigirUsuario().getIdUsuario(), referencia);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void atenderPropuesta(Long destinatario, Long referencia) {
        notificaciones.marcarEventoLeido(destinatario, TipoNotificacion.PROPUESTA_RECIBIDA, referencia, CalendarioVisitas.ahora());
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void atenderMensajes(Collection<Long> mensajes) {
        if (!mensajes.isEmpty()) {
            notificaciones.marcarEventosLeidos(sesiones.exigirUsuario().getIdUsuario(), TipoNotificacion.MENSAJE_CHAT,
                    mensajes, CalendarioVisitas.ahora());
        }
    }

    @Transactional(readOnly = true)
    public long contarSinLeer() { return notificaciones.contarSinLeer(sesiones.exigirUsuario().getIdUsuario()); }

    @Transactional(readOnly = true)
    public Page<Notificacion> listar(int numeroPagina, boolean soloNoLeidas) {
        Validaciones.numero(numeroPagina, 1, 1_000_000, "página");
        Long cuenta = sesiones.exigirUsuario().getIdUsuario();
        var pagina = notificaciones.listarPropias(cuenta, soloNoLeidas, PageRequest.of(numeroPagina - 1, TAMANO_PAGINA));
        if (numeroPagina > 1 && pagina.isEmpty()) {
            return notificaciones.listarPropias(cuenta, soloNoLeidas,
                    PageRequest.of(Math.max(0, pagina.getTotalPages() - 1), TAMANO_PAGINA));
        }
        return pagina;
    }

    @Transactional
    public String abrir(Long identificador) {
        Long cuenta = sesiones.exigirUsuario().getIdUsuario();
        Notificacion aviso = exigirPropia(identificador, cuenta);
        notificaciones.marcarLeida(identificador, cuenta, CalendarioVisitas.ahora());
        return aviso.getDestino();
    }

    @Transactional(readOnly = true)
    public String destinoPropio(Long identificador) { return exigirPropia(identificador, sesiones.exigirUsuario().getIdUsuario()).getDestino(); }

    @Transactional
    public void guardarPreferenciasCorreo(boolean visitas, boolean anuncios, boolean alquileres, boolean busquedas) {
        var usuario = sesiones.bloquearUsuario();
        int preferencias = CategoriaAvisoCorreo.preferencias(visitas, anuncios, alquileres, busquedas);
        if (preferencias != 0 && !usuario.isCorreoVerificado()) {
            throw ExcepcionOperacion.conflicto("Confirma tu correo antes de activar los avisos.");
        }
        usuario.configurarAvisosCorreo(preferencias);
    }

    @Transactional
    public void marcarLeida(Long identificador) {
        Long cuenta = sesiones.exigirUsuario().getIdUsuario();
        exigirPropia(identificador, cuenta);
        notificaciones.marcarLeida(identificador, cuenta, CalendarioVisitas.ahora());
    }

    @Transactional
    public void marcarTodasLeidas() {
        notificaciones.marcarTodasLeidas(sesiones.exigirUsuario().getIdUsuario(), CalendarioVisitas.ahora());
    }

    private Notificacion exigirPropia(Long identificador, Long cuenta) {
        Validaciones.identificador(identificador);
        return notificaciones.buscarPropia(identificador, cuenta).orElseThrow(ExcepcionOperacion::noEncontrado);
    }
}
