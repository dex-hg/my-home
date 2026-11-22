package pe.utp.myhome.alquileres;

import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.Validaciones;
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
    private final ServicioSesion sesiones;
    private final ServicioVisitas visitas;
    private final ServicioNotificaciones notificaciones;
    private final RepositorioRegistrosAlquiler registros;

    public ServicioAlquileres(RepositorioAlquileres propuestas, RepositorioInmuebles inmuebles,
                             RepositorioCitas citas,
                             ServicioSesion sesiones, ServicioVisitas visitas, ServicioNotificaciones notificaciones,
                             RepositorioRegistrosAlquiler registros) {
        this.propuestas = propuestas;
        this.inmuebles = inmuebles;
        this.citas = citas;
        this.sesiones = sesiones;
        this.visitas = visitas;
        this.notificaciones = notificaciones;
        this.registros = registros;
    }

    @Transactional
    public PropuestaAlquiler proponer(Long idCita, Long versionInmueble, CondicionesAlquiler acuerdo) {
        Usuario propietario = sesiones.exigirRol("PROPIETARIO");
        Validaciones.identificador(idCita);
        if (versionInmueble == null || versionInmueble < 0) {
            throw ExcepcionOperacion.datosInvalidos("Actualiza la agenda y revisa los importes antes de proponer el alquiler.");
        }
        Long idInmueble = citas.buscarIdInmueble(idCita).orElseThrow(ExcepcionOperacion::noEncontrado);
        Inmueble inmueble = bloquearInmueble(idInmueble);
        if (!propietario.getIdUsuario().equals(inmueble.getIdPropietario())) { throw ExcepcionOperacion.prohibido(); }
        if (!ServicioInmuebles.habilitadoParaVisitas(inmueble)) {
            throw ExcepcionOperacion.conflicto("El inmueble debe estar publicado para enviar una nueva propuesta.");
        }
        CitaVisita cita = exigirCitaElegible(idCita, inmueble);
        if (propietario.getIdUsuario().equals(cita.getIdInquilino())) { throw ExcepcionOperacion.prohibido(); }
        var cuentas = sesiones.bloquearCuentas(propietario.getIdUsuario(), cita.getIdInquilino());
        sesiones.exigirSesionVigente(cuentas.primera());
        var ahora = CalendarioVisitas.ahora();
        Usuario inquilino = cuentas.segunda();
        exigirCuentaActiva(inquilino, ahora);
        var vigente = propuestas.buscarVigente(idInmueble);
        if (vigente.isPresent()) {
            PropuestaAlquiler anterior = vigente.get();
            if (anterior.isPendiente() && idCita.equals(anterior.getIdCita()) && acuerdo != null
                    && acuerdo.inicio().equals(anterior.getFechaInicio()) && acuerdo.fin().equals(anterior.getFechaFin())
                    && acuerdo.detalle().equals(anterior.getCondiciones())) { return anterior; }
            throw ExcepcionOperacion.conflicto("Este inmueble ya tiene una propuesta pendiente. Retírala antes de enviar otra.");
        }
        if (!Objects.equals(versionInmueble, inmueble.getVersion())) {
            throw ExcepcionOperacion.conflicto("El anuncio cambió. Actualiza la agenda y revisa sus importes.");
        }
        if (!cita.permiteProponer(ahora)) {
            throw ExcepcionOperacion.conflicto("Puedes enviar la propuesta desde el inicio de una visita con fecha registrada.");
        }
        if (acuerdo == null || acuerdo.inicio().isBefore(ahora.toLocalDate())) {
            throw ExcepcionOperacion.datosInvalidos("El inicio del alquiler debe ser hoy o una fecha posterior.");
        }
        if (inmueble.getPrecioMensualSoles() == null || inmueble.getPrecioMensualSoles().signum() <= 0
                || inmueble.getGarantiaSoles() == null || inmueble.getGarantiaSoles().signum() < 0) {
            throw ExcepcionOperacion.conflicto("El anuncio debe tener un precio y una garantía válidos antes de proponer el alquiler.");
        }
        PropuestaAlquiler propuesta = propuestas.saveAndFlush(
                new PropuestaAlquiler(inmueble, idCita, propietario, inquilino, ahora, acuerdo));
        notificaciones.registrar(inquilino.getIdUsuario(), TipoNotificacion.PROPUESTA_RECIBIDA, propuesta.getIdPropuesta(),
                propietario.getNombreCompleto() + " te ha propuesto el alquiler de " + propuesta.getTituloInmueble()
                        + ". Revisa los importes, las fechas y las condiciones antes de responder.");
        return propuesta;
    }

    @Transactional
    public void aceptar(Long idPropuesta) {
        Usuario inquilino = sesiones.exigirUsuario();
        Inmueble inmueble = bloquearDePropuesta(idPropuesta);
        Long titular = Objects.requireNonNullElse(inmueble.getIdPropietario(), inquilino.getIdUsuario());
        var cuentas = sesiones.bloquearCuentas(inquilino.getIdUsuario(), titular);
        sesiones.exigirSesionVigente(cuentas.primera());
        PropuestaAlquiler propuesta = exigirPropuesta(idPropuesta);
        if (!inquilino.getIdUsuario().equals(propuesta.getIdInquilino())) { throw ExcepcionOperacion.prohibido(); }
        if (propuesta.isAceptada()) { return; }
        exigirPendiente(propuesta);
        exigirDisponible(inmueble);
        if (!Objects.equals(inmueble.getIdPropietario(), propuesta.getIdPropietario())) {
            throw ExcepcionOperacion.conflicto("El titular del inmueble cambió. El propietario actual debe enviar una nueva propuesta.");
        }
        Usuario propietario = cuentas.segunda();
        var ahora = CalendarioVisitas.ahora();
        if (propuesta.getFechaFin() != null && propuesta.getFechaFin().isBefore(ahora.toLocalDate())) {
            throw ExcepcionOperacion.conflicto("El plazo de alquiler propuesto ya pasó. Solicita una propuesta con nuevas fechas.");
        }
        exigirCuentaActiva(propietario, ahora);
        if (!"PROPIETARIO".equals(propietario.getRol())) { throw ExcepcionOperacion.prohibido(); }
        CitaVisita cita = exigirCitaElegible(propuesta.getIdCita(), inmueble);
        if (!propuesta.getIdInquilino().equals(cita.getIdInquilino())) { throw ExcepcionOperacion.prohibido(); }
        propuesta.resolver(PropuestaAlquiler.ACEPTADA, ahora);
        inmueble.marcarAlquilado();
        // El registro referencia la propuesta ya aceptada dentro de esta transacción.
        propuestas.flush();
        registros.save(new Alquiler(propuesta, ahora));
        visitas.cancelarPorAlquiler(inmueble.getIdInmueble(), propuesta.getIdCita(), inquilino.getIdUsuario());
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

    @Transactional(propagation = Propagation.MANDATORY)
    public void retirarPorVeto(Long cuenta, Long veto, OffsetDateTime ahora) {
        for (var propuesta : propuestas.listarPendientesDeCuenta(cuenta)) {
            propuesta.retirarPorVeto(veto, ahora);
            boolean vetoPropietario = cuenta.equals(propuesta.getIdPropietario());
            Long contraparte = vetoPropietario ? propuesta.getIdInquilino() : propuesta.getIdPropietario();
            notificaciones.atenderPropuesta(propuesta.getIdInquilino(), propuesta.getIdPropuesta());
            notificaciones.registrar(contraparte, vetoPropietario ? TipoNotificacion.PROPUESTA_VETO_INQUILINO
                            : TipoNotificacion.PROPUESTA_VETO_DUENO, propuesta.getIdPropuesta(),
                    "Administración retiró la propuesta para «" + propuesta.getTituloInmueble() + "» por un veto de cuenta.");
        }
    }

    @Transactional(readOnly = true)
    public List<PropuestaAlquiler> listarEnviadas() {
        return propuestas.listarEnviadas(sesiones.exigirRol("PROPIETARIO").getIdUsuario());
    }

    @Transactional(readOnly = true)
    public List<PropuestaAlquiler> listarRecibidas() {
        return propuestas.listarRecibidas(sesiones.exigirUsuario().getIdUsuario());
    }

    @Transactional(readOnly = true)
    public long contarEnviadasPendientes() {
        return propuestas.contarEnviadasPendientes(sesiones.exigirRol("PROPIETARIO").getIdUsuario());
    }

    @Transactional(readOnly = true)
    public Page<PropuestaAlquiler> resumirRecibidasPendientes() {
        return propuestas.recibidasPendientes(sesiones.exigirUsuario().getIdUsuario(), PageRequest.of(0, 3));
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

    private void exigirCuentaActiva(Usuario cuenta, OffsetDateTime ahora) {
        if (!cuenta.accesoDisponible(ahora)) {
            throw ExcepcionOperacion.conflicto("Una de las cuentas no está disponible para continuar con el alquiler.");
        }
    }

    private void exigirDisponible(Inmueble inmueble) {
        if (!ServicioInmuebles.ofertaAprobada(inmueble)) {
            throw ExcepcionOperacion.conflicto("El inmueble debe estar aprobado y disponible para concretar el alquiler.");
        }
    }

    private void exigirPendiente(PropuestaAlquiler propuesta) {
        if (!propuesta.isPendiente()) { throw ExcepcionOperacion.conflicto("Esta propuesta ya fue resuelta. Actualiza la página."); }
    }
}
