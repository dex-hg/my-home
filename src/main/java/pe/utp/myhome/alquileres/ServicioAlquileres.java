package pe.utp.myhome.alquileres;

import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.Validaciones;
import pe.utp.myhome.cuenta.RepositorioUsuarios;
import pe.utp.myhome.cuenta.Usuario;
import pe.utp.myhome.inmuebles.Inmueble;
import pe.utp.myhome.inmuebles.RepositorioInmuebles;
import pe.utp.myhome.inmuebles.ServicioInmuebles;
import pe.utp.myhome.seguridad.ServicioSesion;
import pe.utp.myhome.notificaciones.ServicioNotificaciones;
import pe.utp.myhome.notificaciones.TipoNotificacion;
import pe.utp.myhome.visitas.CalendarioVisitas;
import pe.utp.myhome.visitas.CitaVisita;
import pe.utp.myhome.visitas.RepositorioCitas;
import pe.utp.myhome.visitas.ServicioVisitas;

@Service
public class ServicioAlquileres {
    private final RepositorioAlquileres propuestas;
    private final RepositorioInmuebles inmuebles;
    private final RepositorioCitas citas;
    private final RepositorioUsuarios usuarios;
    private final ServicioSesion sesiones;
    private final ServicioVisitas visitas;
    private final ServicioNotificaciones notificaciones;

    public ServicioAlquileres(RepositorioAlquileres propuestas, RepositorioInmuebles inmuebles,
                             RepositorioCitas citas, RepositorioUsuarios usuarios,
                             ServicioSesion sesiones, ServicioVisitas visitas, ServicioNotificaciones notificaciones) {
        this.propuestas = propuestas;
        this.inmuebles = inmuebles;
        this.citas = citas;
        this.usuarios = usuarios;
        this.sesiones = sesiones;
        this.visitas = visitas;
        this.notificaciones = notificaciones;
    }

    @Transactional
    public PropuestaAlquiler proponer(Long idCita, Long versionInmueble) {
        Usuario propietario = sesiones.exigirRol("PROPIETARIO");
        Validaciones.identificador(idCita);
        if (versionInmueble == null || versionInmueble < 0) {
            throw ExcepcionOperacion.datosInvalidos("Actualiza la agenda y revisa los importes antes de proponer el alquiler.");
        }
        Long idInmueble = citas.buscarIdInmueble(idCita).orElseThrow(ExcepcionOperacion::noEncontrado);
        Inmueble inmueble = bloquearInmueble(idInmueble);
        if (!propietario.getIdUsuario().equals(inmueble.getIdPropietario())) { throw ExcepcionOperacion.prohibido(); }
        exigirDisponible(inmueble);
        var vigente = propuestas.buscarVigente(idInmueble);
        if (vigente.isPresent()) {
            PropuestaAlquiler anterior = vigente.get();
            if (anterior.isPendiente() && idCita.equals(anterior.getIdCita())) { return anterior; }
            throw ExcepcionOperacion.conflicto("Este inmueble ya tiene una propuesta pendiente. Retírala antes de enviar otra.");
        }
        if (!Objects.equals(versionInmueble, inmueble.getVersion())) {
            throw ExcepcionOperacion.conflicto("El anuncio cambió. Actualiza la agenda y revisa sus importes.");
        }
        CitaVisita cita = exigirCitaElegible(idCita, inmueble);
        var ahora = CalendarioVisitas.ahora();
        if (!cita.permiteProponer(ahora)) {
            throw ExcepcionOperacion.conflicto("Puedes enviar la propuesta desde el inicio de una visita con fecha registrada.");
        }
        Usuario inquilino = exigirCuentaActiva(cita.getIdInquilino());
        if (propietario.getIdUsuario().equals(inquilino.getIdUsuario())) { throw ExcepcionOperacion.prohibido(); }
        if (inmueble.getPrecioMensualSoles() == null || inmueble.getPrecioMensualSoles().signum() <= 0
                || inmueble.getGarantiaSoles() == null || inmueble.getGarantiaSoles().signum() < 0) {
            throw ExcepcionOperacion.conflicto("El anuncio debe tener un precio y una garantía válidos antes de proponer el alquiler.");
        }
        PropuestaAlquiler propuesta = propuestas.saveAndFlush(
                new PropuestaAlquiler(inmueble, idCita, propietario, inquilino, ahora));
        notificaciones.registrar(inquilino.getIdUsuario(), TipoNotificacion.PROPUESTA_RECIBIDA, propuesta.getIdPropuesta(),
                propietario.getNombreCompleto() + " te ha propuesto el alquiler de " + propuesta.getTituloInmueble()
                        + ". Revisa los importes y responde.");
        return propuesta;
    }

    @Transactional
    public void aceptar(Long idPropuesta) {
        Usuario inquilino = sesiones.exigirUsuario();
        Inmueble inmueble = bloquearDePropuesta(idPropuesta);
        PropuestaAlquiler propuesta = exigirPropuesta(idPropuesta);
        if (!inquilino.getIdUsuario().equals(propuesta.getIdInquilino())) { throw ExcepcionOperacion.prohibido(); }
        if (propuesta.isAceptada()) { return; }
        exigirPendiente(propuesta);
        exigirDisponible(inmueble);
        if (!Objects.equals(inmueble.getIdPropietario(), propuesta.getIdPropietario())) {
            throw ExcepcionOperacion.conflicto("El titular del inmueble cambió. El propietario actual debe enviar una nueva propuesta.");
        }
        Usuario propietario = exigirCuentaActiva(propuesta.getIdPropietario());
        if (!"PROPIETARIO".equals(propietario.getRol())) { throw ExcepcionOperacion.prohibido(); }
        CitaVisita cita = exigirCitaElegible(propuesta.getIdCita(), inmueble);
        if (!propuesta.getIdInquilino().equals(cita.getIdInquilino())) { throw ExcepcionOperacion.prohibido(); }
        propuesta.resolver(PropuestaAlquiler.ACEPTADA, CalendarioVisitas.ahora());
        inmueble.marcarAlquilado();
        visitas.cancelarPorAlquiler(inmueble.getIdInmueble(), propuesta.getIdCita(), inquilino.getIdUsuario());
        propuestas.saveAndFlush(propuesta);
        notificaciones.atenderPropuesta(idPropuesta);
        notificaciones.registrar(propuesta.getIdPropietario(), TipoNotificacion.PROPUESTA_ACEPTADA, idPropuesta,
                propuesta.getNombreInquilino() + " confirmó el alquiler de " + propuesta.getTituloInmueble() + ".");
    }

    @Transactional
    public void rechazar(Long idPropuesta) {
        Usuario inquilino = sesiones.exigirUsuario();
        bloquearDePropuesta(idPropuesta);
        PropuestaAlquiler propuesta = exigirPropuesta(idPropuesta);
        if (!inquilino.getIdUsuario().equals(propuesta.getIdInquilino())) { throw ExcepcionOperacion.prohibido(); }
        if (PropuestaAlquiler.RECHAZADA.equals(propuesta.getEstado())) { return; }
        exigirPendiente(propuesta);
        propuesta.resolver(PropuestaAlquiler.RECHAZADA, CalendarioVisitas.ahora());
        notificaciones.atenderPropuesta(idPropuesta);
        notificaciones.registrar(propuesta.getIdPropietario(), TipoNotificacion.PROPUESTA_RECHAZADA, idPropuesta,
                propuesta.getNombreInquilino() + " rechazó la propuesta para " + propuesta.getTituloInmueble() + ".");
    }

    @Transactional
    public void retirar(Long idPropuesta) {
        Usuario propietario = sesiones.exigirRol("PROPIETARIO");
        bloquearDePropuesta(idPropuesta);
        PropuestaAlquiler propuesta = exigirPropuesta(idPropuesta);
        if (!propietario.getIdUsuario().equals(propuesta.getIdPropietario())) { throw ExcepcionOperacion.prohibido(); }
        if (PropuestaAlquiler.RETIRADA.equals(propuesta.getEstado())) { return; }
        exigirPendiente(propuesta);
        propuesta.resolver(PropuestaAlquiler.RETIRADA, CalendarioVisitas.ahora());
        notificaciones.registrar(propuesta.getIdInquilino(), TipoNotificacion.PROPUESTA_RETIRADA, idPropuesta,
                propuesta.getNombrePropietario() + " retiró la propuesta para " + propuesta.getTituloInmueble() + ".");
    }

    @Transactional(readOnly = true)
    public List<PropuestaAlquiler> listarEnviadas() {
        return propuestas.listarEnviadas(sesiones.exigirRol("PROPIETARIO").getIdUsuario());
    }

    @Transactional(readOnly = true)
    public List<PropuestaAlquiler> listarRecibidas() {
        return propuestas.listarRecibidas(sesiones.exigirUsuario().getIdUsuario());
    }

    private Inmueble bloquearDePropuesta(Long idPropuesta) {
        Validaciones.identificador(idPropuesta);
        Long idInmueble = propuestas.buscarIdInmueble(idPropuesta).orElseThrow(ExcepcionOperacion::noEncontrado);
        return bloquearInmueble(idInmueble);
    }

    private Inmueble bloquearInmueble(Long idInmueble) {
        return inmuebles.buscarBloqueado(idInmueble).orElseThrow(ExcepcionOperacion::noEncontrado);
    }

    private PropuestaAlquiler exigirPropuesta(Long idPropuesta) {
        // Se carga después de bloquear el inmueble para observar el estado confirmado por otras solicitudes.
        return propuestas.findById(idPropuesta).orElseThrow(ExcepcionOperacion::noEncontrado);
    }

    private CitaVisita exigirCitaElegible(Long idCita, Inmueble inmueble) {
        CitaVisita cita = citas.findById(idCita).orElseThrow(ExcepcionOperacion::noEncontrado);
        if (!inmueble.getIdInmueble().equals(cita.getIdInmueble()) || !cita.tieneVisitanteConfirmado()) {
            throw ExcepcionOperacion.conflicto("La propuesta necesita una visita registrada y no cancelada de ese inquilino.");
        }
        return cita;
    }

    private Usuario exigirCuentaActiva(Long idCuenta) {
        return usuarios.findById(idCuenta).filter(cuenta -> "ACTIVO".equals(cuenta.getEstadoCuenta()))
                .orElseThrow(() -> ExcepcionOperacion.conflicto("Una de las cuentas ya no está activa. No se puede confirmar el alquiler."));
    }

    private void exigirDisponible(Inmueble inmueble) {
        if (!ServicioInmuebles.habilitadoParaVisitas(inmueble)) {
            throw ExcepcionOperacion.conflicto("El inmueble debe estar aprobado y disponible para concretar el alquiler.");
        }
    }

    private void exigirPendiente(PropuestaAlquiler propuesta) {
        if (!propuesta.isPendiente()) { throw ExcepcionOperacion.conflicto("Esta propuesta ya fue resuelta. Actualiza la página."); }
    }
}
