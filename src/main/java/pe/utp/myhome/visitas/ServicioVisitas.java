package pe.utp.myhome.visitas;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.Validaciones;
import pe.utp.myhome.cuenta.Usuario;
import pe.utp.myhome.inmuebles.DatosInmuebleVista;
import pe.utp.myhome.inmuebles.Inmueble;
import pe.utp.myhome.inmuebles.RepositorioInmuebles;
import pe.utp.myhome.inmuebles.ServicioInmuebles;
import pe.utp.myhome.seguridad.ServicioSesion;
import pe.utp.myhome.notificaciones.ServicioNotificaciones;
import pe.utp.myhome.notificaciones.TipoNotificacion;

@Service
public class ServicioVisitas {
    private final RepositorioCitas citas;
    private final RepositorioInmuebles inmuebles;
    private final ServicioSesion sesiones;
    private final ServicioNotificaciones notificaciones;
    private final ServicioDisponibilidad horarios;

    public ServicioVisitas(RepositorioCitas citas, RepositorioInmuebles inmuebles,
                           ServicioSesion sesiones, ServicioNotificaciones notificaciones, ServicioDisponibilidad horarios) {
        this.citas = citas;
        this.inmuebles = inmuebles;
        this.sesiones = sesiones;
        this.notificaciones = notificaciones;
        this.horarios = horarios;
    }

    public record TurnoDisponible(String valor, String etiqueta) { }
    public record DiaDisponible(LocalDate fecha, String etiqueta, List<TurnoDisponible> turnos) { }
    public record VisitaPropia(CitaVisita cita, DatosInmuebleVista datosAnuncio) { }

    @Transactional
    public CitaVisita reservar(DatosReserva datos) {
        Usuario inquilino = sesiones.exigirUsuario();
        Validaciones.identificador(datos.idInmueble());
        String telefono = Validaciones.texto(datos.telefonoInquilino(), 9, 9, "teléfono");
        if (!telefono.matches("[0-9]{9}")) { throw ExcepcionOperacion.datosInvalidos("El teléfono debe tener nueve dígitos."); }
        OffsetDateTime inicio = CalendarioVisitas.leerInicio(datos.fechaHoraVisita());
        Inmueble inmueble = inmuebles.buscarBloqueado(datos.idInmueble()).orElseThrow(ExcepcionOperacion::noEncontrado);
        if (!ServicioInmuebles.habilitadoParaVisitas(inmueble)) {
            throw ExcepcionOperacion.conflicto("El inmueble no está habilitado para recibir visitas.");
        }
        if (inquilino.getIdUsuario().equals(inmueble.getIdPropietario())) { throw ExcepcionOperacion.prohibido(); }

        Long visitante = inquilino.getIdUsuario();
        Long propietario = inmueble.getIdPropietario();
        // El inmueble se bloquea primero. Las dos agendas personales se bloquean por ID.
        var cuentas = sesiones.bloquearCuentas(visitante, propietario);
        sesiones.exigirSesionVigente(cuentas.primera());
        OffsetDateTime ahora = CalendarioVisitas.ahora();
        if (!ServicioInmuebles.titularHabilitado(cuentas.segunda(), ahora)) {
            throw ExcepcionOperacion.conflicto("El inmueble no está habilitado para recibir visitas.");
        }
        int hijos = cantidad(datos.tieneHijos(), datos.cantidadHijosCita(), 8, "hijos");
        int mascotas = cantidad(datos.tieneMascotas(), datos.cantidadMascotasCita(), 5, "mascotas");
        if (hijos > inmueble.capacidadHijos() || mascotas > inmueble.capacidadMascotas()) {
            throw ExcepcionOperacion.datosInvalidos("La composición declarada no coincide con lo admitido en este anuncio.");
        }
        var existente = citas.findByIdInmuebleAndInicioVisitaAndEstadoCita(datos.idInmueble(), inicio, CitaVisita.CONFIRMADA);
        if (existente.isPresent() && visitante.equals(existente.get().getIdInquilino())) {
            return existente.get();
        }
        horarios.exigirTurno(inmueble.getIdInmueble(), inicio, ahora);
        if (existente.isPresent()) {
            throw ExcepcionOperacion.conflicto("Ese turno acaba de ser reservado. Elige otro horario.");
        }
        int minutos = CalendarioVisitas.MINUTOS_POR_VISITA;
        if (!citas.ocupaciones(visitante, propietario, inicio.minusMinutes(minutos), inicio.plusMinutes(minutos)).isEmpty()) {
            throw ExcepcionOperacion.conflicto("Ese turno acaba de ser reservado o coincide con otra visita. Elige otro horario.");
        }
        CitaVisita nueva = new CitaVisita();
        nueva.setIdInmueble(inmueble.getIdInmueble());
        nueva.setIdInquilino(inquilino.getIdUsuario());
        nueva.setTituloInmueble(inmueble.getTitulo());
        nueva.setDireccionInmueble(inmueble.getDireccionReferencia());
        nueva.setNombreInquilino(inquilino.getNombreCompleto());
        nueva.setDniInquilino(inquilino.getDni());
        nueva.setCorreoInquilino(inquilino.getCorreo());
        nueva.setTelefonoInquilino(telefono);
        nueva.setInicioVisita(inicio);
        nueva.setEstadoCita(CitaVisita.CONFIRMADA);
        nueva.setDetalleMascotaInquilino("Pareja: " + (afirmativo(datos.conPareja()) ? "Sí" : "No")
                + " | Hijos: " + hijos + " | Mascotas: " + mascotas);
        CitaVisita reserva = citas.saveAndFlush(nueva);
        notificaciones.registrar(inmueble.getIdPropietario(), TipoNotificacion.VISITA_RESERVADA, reserva.getIdCita(), null,
                reserva.getNombreInquilino() + " reservó una visita a «" + reserva.getTituloInmueble()
                        + "» para " + reserva.getHorarioVisible() + ". Consulta los detalles en tu agenda.", reserva.getHorarioVisible());
        return reserva;
    }

    @Transactional
    public void cancelar(Long identificador) {
        Usuario actor = sesiones.exigirUsuario();
        Validaciones.identificador(identificador);
        Long idInmueble = citas.buscarIdInmueble(identificador).orElseThrow(ExcepcionOperacion::noEncontrado);
        Inmueble inmueble = inmuebles.buscarBloqueado(idInmueble).orElseThrow(ExcepcionOperacion::noEncontrado);
        CitaVisita cita = citas.findById(identificador).orElseThrow(ExcepcionOperacion::noEncontrado);
        if (!Objects.equals(actor.getIdUsuario(), cita.getIdInquilino())
                && !Objects.equals(actor.getIdUsuario(), inmueble.getIdPropietario())
                && !"ADMIN".equals(actor.getRol())) { throw ExcepcionOperacion.prohibido(); }
        if (CitaVisita.CANCELADA.equals(cita.getEstadoCita())) { return; }
        OffsetDateTime ahora = CalendarioVisitas.ahora();
        if (!cita.estaActiva(ahora)) {
            throw ExcepcionOperacion.conflicto("Esta cita ya está en el historial.");
        }
        cita.cancelar(actor.getIdUsuario(), ahora, null);
        boolean cancelaVisitante = Objects.equals(actor.getIdUsuario(), cita.getIdInquilino());
        boolean cancelaPropietario = Objects.equals(actor.getIdUsuario(), inmueble.getIdPropietario());
        String responsable = cancelaVisitante ? "El visitante" : cancelaPropietario ? "El propietario" : "Administración";
        String contenido = responsable + " canceló la visita a «" + cita.getTituloInmueble() + "» del "
                + cita.getHorarioVisible() + ". El registro se conserva en el historial de visitas.";
        if (!cancelaPropietario && inmueble.getIdPropietario() != null) {
            notificaciones.registrar(inmueble.getIdPropietario(), TipoNotificacion.VISITA_CANCELADA_AL_PROPIETARIO,
                    cita.getIdCita(), contenido);
        }
        if (!cancelaVisitante && cita.getIdInquilino() != null) {
            notificaciones.registrar(cita.getIdInquilino(), TipoNotificacion.VISITA_CANCELADA_AL_VISITANTE,
                    cita.getIdCita(), contenido);
        }
    }

    /** Se ejecuta dentro de la decisión administrativa con el inmueble bloqueado. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void cancelarPorRechazo(Long idInmueble, Long administrador) {
        OffsetDateTime ahora = CalendarioVisitas.ahora();
        citas.findByIdInmuebleAndEstadoCitaAndInicioVisitaAfter(idInmueble, CitaVisita.CONFIRMADA, ahora)
                .forEach(cita -> {
                    cita.cancelar(administrador, ahora, CitaVisita.INMUEBLE_RECHAZADO);
                    if (cita.getIdInquilino() != null) {
                        notificaciones.registrar(cita.getIdInquilino(), TipoNotificacion.VISITA_CANCELADA_POR_RECHAZO,
                                cita.getIdCita(), "Tu visita a «" + cita.getTituloInmueble()
                                        + "» fue cancelada porque el anuncio se retiró de publicación."
                                        + " El registro y el motivo se conservan en Mis visitas.");
                    }
                });
    }

    /** Comparte el bloqueo del inmueble y la transacción que confirma el alquiler. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void cancelarPorAlquiler(Long idInmueble, Long idCitaElegida, Long idConfirmador) {
        OffsetDateTime ahora = CalendarioVisitas.ahora();
        citas.findByIdInmuebleAndEstadoCitaAndInicioVisitaAfter(idInmueble, CitaVisita.CONFIRMADA, ahora)
                .stream().filter(cita -> !cita.getIdCita().equals(idCitaElegida))
                .forEach(cita -> {
                    cita.cancelar(idConfirmador, ahora, CitaVisita.INMUEBLE_ALQUILADO);
                    if (cita.getIdInquilino() != null) {
                        notificaciones.registrar(cita.getIdInquilino(), TipoNotificacion.VISITA_CANCELADA_POR_ALQUILER,
                                cita.getIdCita(), "Tu visita a " + cita.getTituloInmueble()
                                        + " fue cancelada porque se confirmó el alquiler. El registro y el motivo se conservan en Mis visitas.");
                    }
                });
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void cancelarPorVeto(Long cuenta, Long veto, Long responsable, OffsetDateTime ahora) {
        for (var afectada : citas.listarFuturasDeCuenta(cuenta, ahora)) {
            CitaVisita cita = afectada.getCita();
            cita.cancelarPorVeto(veto, responsable, ahora);
            boolean vetoVisitante = cuenta.equals(cita.getIdInquilino());
            Long contraparte = vetoVisitante ? afectada.getIdPropietario() : cita.getIdInquilino();
            if (contraparte == null || cuenta.equals(contraparte)) { continue; }
            TipoNotificacion tipo = vetoVisitante ? TipoNotificacion.VISITA_VETO_AGENDA : TipoNotificacion.VISITA_VETO_VISITANTE;
            notificaciones.registrar(contraparte, tipo, cita.getIdCita(), "Administración canceló la visita a «"
                    + cita.getTituloInmueble() + "» del " + cita.getHorarioVisible() + " por un veto de cuenta.");
        }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void actualizarDireccionPorCorreccion(Inmueble inmueble, Long decision) {
        var avisados = new HashSet<Long>();
        var futuras = citas.findByIdInmuebleAndEstadoCitaAndInicioVisitaAfter(inmueble.getIdInmueble(),
                CitaVisita.CONFIRMADA, CalendarioVisitas.ahora());
        for (CitaVisita cita : futuras) {
            cita.setDireccionInmueble(inmueble.getDireccionReferencia());
            if (cita.getIdInquilino() != null && avisados.add(cita.getIdInquilino())) {
                notificaciones.registrar(cita.getIdInquilino(), TipoNotificacion.VISITA_UBICACION_CORREGIDA, decision,
                        "Se actualizó la ubicación de «" + inmueble.getTitulo() + "». La dirección aprobada es "
                                + inmueble.getDireccionReferencia() + ". Tus visitas conservan sus horarios.");
            }
        }
    }

    @Transactional(readOnly = true)
    public List<DiaDisponible> disponibilidad(Inmueble inmueble, Long visitante, OffsetDateTime ahora) {
        if (!ServicioInmuebles.habilitadoParaVisitas(inmueble) || visitante.equals(inmueble.getIdPropietario())
                || !inmuebles.estaPublicado(inmueble.getIdInmueble())) {
            return null;
        }
        OffsetDateTime inicioVentana = CalendarioVisitas.enLima(ahora);
        OffsetDateTime finVentana = CalendarioVisitas.finVentana(ahora);
        int minutos = CalendarioVisitas.MINUTOS_POR_VISITA;
        var horario = horarios.cargar(inmueble.getIdInmueble());
        var ocupados = new TreeSet<Instant>();
        citas.ocupaciones(visitante, inmueble.getIdPropietario(),
                inicioVentana.minusMinutes(minutos), finVentana.plusMinutes(minutos)).stream()
                .map(OffsetDateTime::toInstant).forEach(ocupados::add);
        return inicioVentana.toLocalDate().datesUntil(finVentana.toLocalDate().plusDays(1)).map(fecha -> {
            var turnos = CalendarioVisitas.turnosDe(fecha, horario).stream()
                    .filter(turno -> turno.isAfter(inicioVentana) && !turno.isAfter(finVentana))
                    .filter(turno -> ocupados.subSet(turno.minusMinutes(minutos).toInstant(), false,
                            turno.plusMinutes(minutos).toInstant(), false).isEmpty())
                    .map(turno -> new TurnoDisponible(turno.toString(), CalendarioVisitas.horaVisible(turno))).toList();
            return new DiaDisponible(fecha, CalendarioVisitas.diaVisible(fecha), turnos);
        }).filter(dia -> !dia.turnos().isEmpty()).toList();
    }

    @Transactional(readOnly = true)
    public List<VisitaPropia> listarPropias() {
        Usuario actor = sesiones.actual();
        if (actor == null) { return List.of(); }
        return citas.listarDeInquilino(actor.getIdUsuario()).stream().map(visita -> {
            Inmueble anuncio = visita.getInmueble();
            return new VisitaPropia(visita.getCita(), ServicioInmuebles.aprobado(anuncio)
                    ? new DatosInmuebleVista(anuncio) : null);
        }).toList();
    }

    @Transactional(readOnly = true)
    public List<CitaVisita> listarAgenda() {
        Usuario actor = sesiones.actual();
        if (actor == null) { return List.of(); }
        if ("ADMIN".equals(actor.getRol())) { return citas.findAll(); }
        return "PROPIETARIO".equals(actor.getRol()) ? citas.listarDePropietario(actor.getIdUsuario()) : List.of();
    }

    @Transactional(readOnly = true)
    public List<CitaVisita> proximasDeCuenta(OffsetDateTime ahora) {
        Usuario usuario = sesiones.exigirUsuario();
        Long cuenta = usuario.getIdUsuario();
        var pagina = PageRequest.of(0, 3);
        return "PROPIETARIO".equals(usuario.getRol()) ? citas.proximasDePropietario(cuenta, ahora, pagina)
                : citas.proximasDeInquilino(cuenta, ahora, pagina);
    }

    @Transactional(readOnly = true)
    public long contarAgendaActiva(Long propietario, OffsetDateTime ahora) {
        return citas.contarActivasDePropietario(propietario, ahora);
    }

    @Transactional(readOnly = true)
    public long contarPropiasActivas(Long visitante, OffsetDateTime ahora) {
        return citas.countByIdInquilinoAndEstadoCitaAndInicioVisitaAfter(visitante, CitaVisita.CONFIRMADA, ahora);
    }

    private int cantidad(String opcion, Integer valor, int maximo, String campo) {
        // El formulario actual envía la cantidad. Las solicitudes anteriores podían incluir el indicador.
        if (opcion == null) {
            if (valor == null) { return 0; }
            Validaciones.numero(valor, 0, maximo, campo);
            return valor;
        }
        if (!afirmativo(opcion)) { return 0; }
        Validaciones.numero(valor, 1, maximo, campo);
        return valor;
    }

    private boolean afirmativo(String opcion) {
        if (opcion == null) { return false; }
        Validaciones.opcion(opcion, Set.of("Sí", "Si", "No"), "composición familiar");
        return !"No".equals(opcion);
    }
}
