package pe.utp.myhome.visitas;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.Validaciones;
import pe.utp.myhome.inmuebles.ServicioInmuebles;
import pe.utp.myhome.model.CitaVisita;
import pe.utp.myhome.model.Inmueble;
import pe.utp.myhome.model.Usuario;
import pe.utp.myhome.repository.CitaVisitaRepository;
import pe.utp.myhome.repository.InmuebleRepository;
import pe.utp.myhome.seguridad.ServicioSesion;

@Service
public class ServicioVisitas {
    private static final Set<String> TURNOS = Set.of("Sábado 10:30 AM - 11:15 AM", "Sábado 03:30 PM - 04:15 PM",
            "Domingo 11:00 AM - 11:45 AM", "Domingo 04:00 PM - 04:45 PM");
    private final CitaVisitaRepository citas;
    private final InmuebleRepository inmuebles;
    private final ServicioSesion sesiones;

    public ServicioVisitas(CitaVisitaRepository citas, InmuebleRepository inmuebles, ServicioSesion sesiones) {
        this.citas = citas;
        this.inmuebles = inmuebles;
        this.sesiones = sesiones;
    }

    @Transactional
    public CitaVisita reservar(DatosReserva datos) {
        Usuario inquilino = sesiones.exigirUsuario();
        Validaciones.identificador(datos.idInmueble());
        String turno = Validaciones.opcion(datos.fechaHoraVisita(), TURNOS, "horario");
        String telefono = Validaciones.texto(datos.telefonoInquilino(), 9, 9, "teléfono");
        if (!telefono.matches("[0-9]{9}")) { throw ExcepcionOperacion.datosInvalidos("El teléfono debe tener nueve dígitos."); }
        Inmueble inmueble = inmuebles.buscarBloqueado(datos.idInmueble()).orElseThrow(ExcepcionOperacion::noEncontrado);
        if (!ServicioInmuebles.aprobado(inmueble) || inmueble.getIdPropietario() == null) {
            throw ExcepcionOperacion.conflicto("El inmueble no está habilitado para recibir visitas.");
        }
        if (inquilino.getIdUsuario().equals(inmueble.getIdPropietario())) { throw ExcepcionOperacion.prohibido(); }
        int hijos = cantidad(datos.tieneHijos(), datos.cantidadHijosCita(), 8, "hijos");
        int mascotas = cantidad(datos.tieneMascotas(), datos.cantidadMascotasCita(), 5, "mascotas");
        if (inmueble.getCantidadMaxHijos() == null || inmueble.getCantidadMaxMascotas() == null
                || hijos > inmueble.getCantidadMaxHijos() || mascotas > inmueble.getCantidadMaxMascotas()) {
            throw ExcepcionOperacion.datosInvalidos("La composición declarada supera la capacidad publicada.");
        }
        var existente = citas.buscarActiva(datos.idInmueble(), turno);
        if (existente.isPresent()) {
            if (inquilino.getIdUsuario().equals(existente.get().getIdInquilino())) { return existente.get(); }
            throw ExcepcionOperacion.conflicto("Ese turno acaba de ser reservado. Elige otro horario.");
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
        nueva.setFechaHoraVisita(turno);
        nueva.setEstadoCita("CONFIRMADA SIN CRUCE");
        nueva.setDetalleMascotaInquilino("Pareja: " + (afirmativo(datos.conPareja()) ? "Sí" : "No")
                + " | Hijos: " + hijos + " | Mascotas: " + mascotas);
        return citas.saveAndFlush(nueva);
    }

    @Transactional
    public void cancelar(Long identificador) {
        Usuario actor = sesiones.exigirUsuario();
        Validaciones.identificador(identificador);
        CitaVisita cita = citas.findById(identificador).orElseThrow(ExcepcionOperacion::noEncontrado);
        Inmueble inmueble = inmuebles.buscarBloqueado(cita.getIdInmueble()).orElseThrow(ExcepcionOperacion::noEncontrado);
        if (!Objects.equals(actor.getIdUsuario(), cita.getIdInquilino())
                && !Objects.equals(actor.getIdUsuario(), inmueble.getIdPropietario())
                && !"ADMIN".equals(actor.getRol())) { throw ExcepcionOperacion.prohibido(); }
        if (!"CANCELADA".equals(cita.getEstadoCita())) {
            cita.setEstadoCita("CANCELADA");
            cita.setIdCancelador(actor.getIdUsuario());
            cita.setFechaCancelacion(OffsetDateTime.now(ZoneOffset.UTC));
        }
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

    private int cantidad(String opcion, Integer valor, int maximo, String campo) {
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
