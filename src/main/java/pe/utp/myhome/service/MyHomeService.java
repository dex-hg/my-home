package pe.utp.myhome.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.utp.myhome.model.CitaVisita;
import pe.utp.myhome.model.Inmueble;
import pe.utp.myhome.model.ResenaVerificada;
import pe.utp.myhome.model.Usuario;
import pe.utp.myhome.repository.CitaVisitaRepository;
import pe.utp.myhome.repository.InmuebleRepository;
import pe.utp.myhome.repository.ResenaRepository;
import pe.utp.myhome.repository.UsuarioRepository;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
public class MyHomeService {

    private final InmuebleRepository inmuebleRepository;
    private final CitaVisitaRepository citaVisitaRepository;
    private final ResenaRepository resenaRepository;
    private final UsuarioRepository usuarioRepository;

    public MyHomeService(InmuebleRepository inmuebleRepository,
                         CitaVisitaRepository citaVisitaRepository,
                         ResenaRepository resenaRepository,
                         UsuarioRepository usuarioRepository) {
        this.inmuebleRepository = inmuebleRepository;
        this.citaVisitaRepository = citaVisitaRepository;
        this.resenaRepository = resenaRepository;
        this.usuarioRepository = usuarioRepository;
    }

    public List<Inmueble> listarTodos() {
        return inmuebleRepository.findAll().stream()
                .sorted(Comparator.comparing(Inmueble::getIdInmueble, Comparator.nullsLast(Comparator.reverseOrder())))
                .collect(Collectors.toList());
    }

    public Optional<Inmueble> buscarInmueblePorId(Long idInmueble) {
        if (idInmueble == null) {
            return Optional.empty();
        }
        return inmuebleRepository.findById(idInmueble);
    }

    public List<Inmueble> filtrarCompatiblesSjl(String tipoOp, String zona, Double presupuestoMax,
                                                Integer habitaciones, String perfilFamiliar,
                                                Integer cantidadHijos, Integer cantidadMascotas,
                                                Boolean soloVerificados) {
        return listarTodos().stream()
                .filter(i -> (tipoOp == null || tipoOp.isEmpty() || tipoOp.equalsIgnoreCase("TODOS")
                        || (i.getTipoOperacion() != null && i.getTipoOperacion().equalsIgnoreCase(tipoOp))))
                .filter(i -> (zona == null || zona.isEmpty() || zona.equalsIgnoreCase("TODAS")
                        || i.getZonaSjl().equalsIgnoreCase(zona)))
                .filter(i -> (presupuestoMax == null || presupuestoMax <= 0
                        || i.getPrecioMensualSoles() <= presupuestoMax))
                .filter(i -> (habitaciones == null || habitaciones <= 0
                        || (habitaciones >= 3 ? i.getHabitaciones() >= 3 : i.getHabitaciones().equals(habitaciones))))
                .filter(i -> (perfilFamiliar == null || perfilFamiliar.isEmpty() || perfilFamiliar.equalsIgnoreCase("TODOS")
                        || (i.getPerfilFamiliar() != null && i.getPerfilFamiliar().toLowerCase().contains(perfilFamiliar.toLowerCase()))))
                .filter(i -> (cantidadHijos == null || cantidadHijos < 0
                        || (i.getCantidadMaxHijos() != null && i.getCantidadMaxHijos() >= cantidadHijos)))
                .filter(i -> (cantidadMascotas == null || cantidadMascotas < 0
                        || (i.getCantidadMaxMascotas() != null && i.getCantidadMaxMascotas() >= cantidadMascotas)))
                .filter(i -> (soloVerificados == null || !soloVerificados
                        || !i.getSelloVerificacion().contains("PENDIENTE")))
                .collect(Collectors.toList());
    }

    @Transactional
    public Inmueble registrarInmueble(Inmueble nuevo) {
        if (nuevo.getPromedioResenas() == null) {
            nuevo.setPromedioResenas(4.9);
        }
        if (nuevo.getTipoOperacion() == null || nuevo.getTipoOperacion().isEmpty()) {
            nuevo.setTipoOperacion("Alquiler");
        }
        if (nuevo.getSelloVerificacion() == null || nuevo.getSelloVerificacion().isEmpty()) {
            nuevo.setSelloVerificacion("PENDIENTE DE VALIDACIÓN");
        }
        if (nuevo.getPerfilFamiliar() == null || nuevo.getPerfilFamiliar().isEmpty()) {
            nuevo.setPerfilFamiliar("Familia con hijos, pareja o persona sola");
        }
        if (nuevo.getCantidadMaxHijos() == null) {
            nuevo.setCantidadMaxHijos(2);
        }
        if (nuevo.getCantidadMaxMascotas() == null) {
            nuevo.setCantidadMaxMascotas(1);
        }
        nuevo.setAceptaMascotas(nuevo.getCantidadMaxMascotas() > 0);
        if (nuevo.getEspeciePermitida() == null || nuevo.getEspeciePermitida().isEmpty() || nuevo.getCantidadMaxMascotas() == 0) {
            nuevo.setEspeciePermitida(nuevo.getCantidadMaxMascotas() > 0 ? "Perros y Gatos" : "Sin mascotas");
        }
        if (nuevo.getImagenUrl() == null || nuevo.getImagenUrl().trim().isEmpty()) {
            nuevo.setImagenUrl("https://images.unsplash.com/photo-1502672260266-1c1ef2d93688?auto=format&fit=crop&w=800&q=80");
        }
        if (nuevo.getLatitud() == null || nuevo.getLongitud() == null) {
            asignarCoordenadasPorZonaSjl(nuevo);
        }
        return inmuebleRepository.save(nuevo);
    }

    private void asignarCoordenadasPorZonaSjl(Inmueble inm) {
        String z = inm.getZonaSjl() != null ? inm.getZonaSjl().toLowerCase() : "";
        if (z.contains("bay")) {
            inm.setLatitud(-11.9598);
            inm.setLongitud(-76.9875);
        } else if (z.contains("campoy")) {
            inm.setLatitud(-12.0165);
            inm.setLongitud(-76.9690);
        } else if (z.contains("z") && z.contains("rate")) {
            inm.setLatitud(-12.0225);
            inm.setLongitud(-77.0010);
        } else if (z.contains("canto")) {
            inm.setLatitud(-11.9752);
            inm.setLongitud(-76.9942);
        } else if (z.contains("flores")) {
            inm.setLatitud(-12.0085);
            inm.setLongitud(-77.0040);
        } else if (z.contains("caja")) {
            inm.setLatitud(-12.0285);
            inm.setLongitud(-77.0125);
        } else if (z.contains("mangomarca")) {
            inm.setLatitud(-12.0110);
            inm.setLongitud(-76.9810);
        } else if (z.contains("carlos")) {
            inm.setLatitud(-11.9860);
            inm.setLongitud(-76.9950);
        } else {
            inm.setLatitud(-12.0015);
            inm.setLongitud(-76.9985);
        }
    }

    @Transactional
    public void aprobarSelloDocumental(Long idInmueble, String tipoSello) {
        inmuebleRepository.findById(idInmueble).ifPresent(inm -> {
            inm.setSelloVerificacion(tipoSello);
            inmuebleRepository.save(inm);
        });
    }

    @Transactional
    public void eliminarInmuebleRechazado(Long idInmueble) {
        if (idInmueble != null) {
            inmuebleRepository.deleteById(idInmueble);
        }
    }

    public boolean existeCruceHorario(Long idInmueble, String fechaHoraVisita) {
        if (idInmueble == null || fechaHoraVisita == null) {
            return false;
        }
        return citaVisitaRepository.findAll().stream()
                .anyMatch(c -> idInmueble.equals(c.getIdInmueble())
                        && fechaHoraVisita.equalsIgnoreCase(c.getFechaHoraVisita())
                        && (c.getEstadoCita() == null || !c.getEstadoCita().contains("CANCELADA")));
    }

    @Transactional
    public CitaVisita agendarVisitaSinCruce(CitaVisita cita) {
        cita.setEstadoCita("CONFIRMADA SIN CRUCE");
        if ((cita.getDireccionInmueble() == null || cita.getDireccionInmueble().isEmpty()) && cita.getIdInmueble() != null) {
            inmuebleRepository.findById(cita.getIdInmueble()).ifPresent(inm ->
                    cita.setDireccionInmueble(inm.getDireccionReferencia() + " — " + inm.getZonaSjl() + ", SJL"));
        }
        return citaVisitaRepository.save(cita);
    }

    @Transactional
    public void cancelarCita(Long idCita) {
        if (idCita != null) {
            citaVisitaRepository.deleteById(idCita);
        }
    }

    public List<CitaVisita> listarCitas() {
        return citaVisitaRepository.findAll().stream()
                .sorted(Comparator.comparing(CitaVisita::getIdCita, Comparator.nullsLast(Comparator.reverseOrder())))
                .collect(Collectors.toList());
    }

    public List<CitaVisita> listarCitasDeUsuario(Usuario usuarioActual, List<Long> idsSesion) {
        return listarCitas().stream()
                .filter(c -> {
                    if (idsSesion != null && c.getIdCita() != null && idsSesion.contains(c.getIdCita())) {
                        return true;
                    }
                    if (usuarioActual != null) {
                        if (usuarioActual.getCorreo() != null && c.getCorreoInquilino() != null
                                && usuarioActual.getCorreo().equalsIgnoreCase(c.getCorreoInquilino())) {
                            return true;
                        }
                        if (usuarioActual.getDni() != null && c.getDniInquilino() != null
                                && usuarioActual.getDni().equalsIgnoreCase(c.getDniInquilino())) {
                            return true;
                        }
                        if (usuarioActual.getNombreCompleto() != null && c.getNombreInquilino() != null
                                && usuarioActual.getNombreCompleto().equalsIgnoreCase(c.getNombreInquilino())) {
                            return true;
                        }
                    }
                    return false;
                })
                .collect(Collectors.toList());
    }

    @Transactional
    public ResenaVerificada publicarResenaVerificada(ResenaVerificada resena) {
        resena.setPromedioSeisCriterios(resena.calcularPromedio());
        ResenaVerificada guardada = resenaRepository.save(resena);
        if (resena.getIdInmueble() != null) {
            inmuebleRepository.findById(resena.getIdInmueble()).ifPresent(inm -> {
                inm.setPromedioResenas(resena.getPromedioSeisCriterios());
                inmuebleRepository.save(inm);
            });
        }
        return guardada;
    }

    @Transactional
    public void eliminarResena(Long idResena) {
        resenaRepository.deleteById(idResena);
    }

    public List<ResenaVerificada> listarResenas() {
        return resenaRepository.findAll().stream()
                .sorted(Comparator.comparing(ResenaVerificada::getIdResena, Comparator.nullsLast(Comparator.reverseOrder())))
                .collect(Collectors.toList());
    }

    public boolean existeCorreo(String correo) {
        if (correo == null || correo.trim().isEmpty()) {
            return false;
        }
        return usuarioRepository.findAll().stream()
                .anyMatch(u -> u.getCorreo() != null && u.getCorreo().equalsIgnoreCase(correo.trim()));
    }

    public boolean existeDni(String dni) {
        if (dni == null || dni.trim().isEmpty()) {
            return false;
        }
        return usuarioRepository.findAll().stream()
                .anyMatch(u -> u.getDni() != null && u.getDni().equalsIgnoreCase(dni.trim()));
    }

    @Transactional
    public Usuario registrarUsuario(Usuario u) {
        if (u.getRol() == null || u.getRol().isEmpty()) {
            u.setRol("INQUILINO");
        }
        u.sincronizarCamposPostgres();
        return usuarioRepository.save(u);
    }

    public Optional<Usuario> autenticarUsuario(String correo, String password) {
        List<Usuario> todos = usuarioRepository.findAll();
        Optional<Usuario> opt = todos.stream()
                .filter(u -> u.getCorreo() != null && u.getCorreo().equalsIgnoreCase(correo))
                .findFirst();
        if (opt.isEmpty() && "andrea@correo.pe".equalsIgnoreCase(correo)) {
            opt = todos.stream().filter(u -> "andrea.sjl@correo.pe".equalsIgnoreCase(u.getCorreo())).findFirst();
        } else if (opt.isEmpty() && "carlos@correo.pe".equalsIgnoreCase(correo)) {
            opt = todos.stream().filter(u -> "carlos.zarate@correo.pe".equalsIgnoreCase(u.getCorreo())).findFirst();
        } else if (opt.isEmpty() && "admin@myhome.pe".equalsIgnoreCase(correo)) {
            opt = todos.stream().filter(u -> "admin@myhome-sjl.pe".equalsIgnoreCase(u.getCorreo())).findFirst();
        }
        return opt.filter(u -> u.getPassword().equals(password));
    }

    public List<Usuario> listarUsuarios() {
        return usuarioRepository.findAll();
    }
}
