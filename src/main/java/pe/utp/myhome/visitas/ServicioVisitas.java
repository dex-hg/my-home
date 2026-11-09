package pe.utp.myhome.visitas;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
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

@Service
public class ServicioVisitas {
    private final RepositorioCitas citas;
    private final RepositorioInmuebles inmuebles;
    private final RepositorioUsuarios usuarios;
    private final ServicioSesion sesiones;
    private final ServicioNotificaciones notificaciones;

    public ServicioVisitas(RepositorioCitas citas, RepositorioInmuebles inmuebles, RepositorioUsuarios usuarios,
                           ServicioSesion sesiones, ServicioNotificaciones notificaciones) {
        this.citas = citas;
        this.inmuebles = inmuebles;
        this.usuarios = usuarios;
        this.sesiones = sesiones;
        this.notificaciones = notificaciones;
    }

    public record TurnoDisponible(String valor, String etiqueta) { }

    @Transactional
    public CitaVisita reservar(DatosReserva datos) {
        Usuario inquilino = sesiones.exigirUsuario();
        Validaciones.identificador(datos.idInmueble());
        String telefono = Validaciones.texto(datos.telefonoInquilino(), 9, 9, "teléfono");
        if (!telefono.matches("[0-9]{9}")) { throw ExcepcionOperacion.datosInvalidos("El teléfono debe tener nueve dígitos."); }
        Inmueble inmueble = inmuebles.buscarBloqueado(datos.idInmueble()).orElseThrow(ExcepcionOperacion::noEncontrado);
        if (!ServicioInmuebles.habilitadoParaVisitas(inmueble)) {
            throw ExcepcionOperacion.conflicto("El inmueble no está habilitado para recibir visitas.");
        }
        if (inquilino.getIdUsuario().equals(inmueble.getIdPropietario())) { throw ExcepcionOperacion.prohibido(); }

        // Todas las reservas adquieren los bloqueos en orden: inmueble, luego visitante.
        usuarios.buscarBloqueado(inquilino.getIdUsuario()).orElseThrow(ExcepcionOperacion::prohibido);
        OffsetDateTime inicio = CalendarioVisitas.validar(datos.fechaHoraVisita(), CalendarioVisitas.ahora());
        int hijos = cantidad(datos.tieneHijos(), datos.cantidadHijosCita(), 8, "hijos");
        int mascotas = cantidad(datos.tieneMascotas(), datos.cantidadMascotasCita(), 5, "mascotas");
        if (hijos > inmueble.capacidadHijos() || mascotas > inmueble.capacidadMascotas()) {
            throw ExcepcionOperacion.datosInvalidos("La composición declarada no coincide con lo admitido en este anuncio.");
        }
        var existente = citas.findByIdInmuebleAndInicioVisitaAndEstadoCita(datos.idInmueble(), inicio, CitaVisita.CONFIRMADA);
        if (existente.isPresent()) {
            if (inquilino.getIdUsuario().equals(existente.get().getIdInquilino())) { return existente.get(); }
            throw ExcepcionOperacion.conflicto("Ese turno acaba de ser reservado. Elige otro horario.");
        }
        if (citas.existsByIdInquilinoAndInicioVisitaAndEstadoCita(inquilino.getIdUsuario(), inicio, CitaVisita.CONFIRMADA)) {
            throw ExcepcionOperacion.conflicto("Ya tienes una visita en ese horario. Elige otro turno.");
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
        notificaciones.registrar(inmueble.getIdPropietario(), TipoNotificacion.VISITA_RESERVADA, reserva.getIdCita(),
                reserva.getNombreInquilino() + " reservó una visita a «" + reserva.getTituloInmueble()
                        + "» para " + reserva.getHorarioVisible() + ". Consulta los detalles en tu agenda.");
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

    @Transactional(readOnly = true)
    public Map<Long, List<TurnoDisponible>> disponibilidad(List<Inmueble> resultados, Long visitante, OffsetDateTime ahora) {
        List<Long> identificadores = resultados.stream()
                .filter(ServicioInmuebles::habilitadoParaVisitas)
                .filter(inmueble -> !visitante.equals(inmueble.getIdPropietario()))
                .map(Inmueble::getIdInmueble).toList();
        if (identificadores.isEmpty()) { return Map.of(); }

        List<OffsetDateTime> turnos = CalendarioVisitas.turnos(ahora);
        OffsetDateTime hasta = turnos.getLast();
        Set<Instant> agendaPersonal = citas.horariosOcupados(visitante, ahora, hasta).stream()
                .map(OffsetDateTime::toInstant).collect(Collectors.toSet());
        Map<Long, Set<Instant>> ocupados = new HashMap<>();
        for (RepositorioCitas.Ocupacion ocupacion : citas.ocupaciones(identificadores, ahora, hasta)) {
            ocupados.computeIfAbsent(ocupacion.getIdInmueble(), clave -> new HashSet<>())
                    .add(ocupacion.getInicioVisita().toInstant());
        }

        Map<Long, List<TurnoDisponible>> disponibles = new HashMap<>();
        for (Long identificador : identificadores) {
            Set<Instant> agendaInmueble = ocupados.getOrDefault(identificador, Set.of());
            disponibles.put(identificador, turnos.stream()
                    .filter(turno -> !agendaPersonal.contains(turno.toInstant()) && !agendaInmueble.contains(turno.toInstant()))
                    .map(turno -> new TurnoDisponible(turno.toString(), CalendarioVisitas.etiqueta(turno)))
                    .toList());
        }
        return disponibles;
    }

    @Transactional(readOnly = true)
    public List<CitaVisita> listarPropias() {
        Usuario actor = sesiones.actual();
        return actor == null ? List.of() : citas.listarDeInquilino(actor.getIdUsuario());
    }

    @Transactional(readOnly = true)
    public List<CitaVisita> listarAgenda() {
        Usuario actor = sesiones.actual();
        if (actor == null) { return List.of(); }
        if ("ADMIN".equals(actor.getRol())) { return citas.findAll(); }
        return "PROPIETARIO".equals(actor.getRol()) ? citas.listarDePropietario(actor.getIdUsuario()) : List.of();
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
