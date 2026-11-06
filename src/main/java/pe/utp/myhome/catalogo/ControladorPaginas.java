package pe.utp.myhome.catalogo;

import jakarta.servlet.http.HttpServletRequest;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.cuenta.Usuario;
import pe.utp.myhome.inmuebles.DatosInmuebleVista;
import pe.utp.myhome.inmuebles.Inmueble;
import pe.utp.myhome.inmuebles.ServicioInmuebles;
import pe.utp.myhome.resenas.ResenaVerificada;
import pe.utp.myhome.resenas.ServicioResenas;
import pe.utp.myhome.seguridad.ServicioSesion;
import pe.utp.myhome.visitas.CalendarioVisitas;
import pe.utp.myhome.visitas.CitaVisita;
import pe.utp.myhome.visitas.ServicioVisitas;

@Controller
public class ControladorPaginas {
    private final ServicioCatalogo catalogo;
    private final ServicioInmuebles inmuebles;
    private final ServicioVisitas visitas;
    private final ServicioResenas resenas;
    private final ServicioSesion sesiones;

    public ControladorPaginas(ServicioCatalogo catalogo, ServicioInmuebles inmuebles, ServicioVisitas visitas,
                            ServicioResenas resenas, ServicioSesion sesiones) {
        this.catalogo = catalogo;
        this.inmuebles = inmuebles;
        this.visitas = visitas;
        this.resenas = resenas;
        this.sesiones = sesiones;
    }

    @GetMapping("/")
    public String inicio(@RequestParam(defaultValue = "inicio") String vista,
                         @RequestParam(defaultValue = "TODOS") String tipoOp,
                         @RequestParam(defaultValue = "TODAS") String zona,
                         @RequestParam(required = false) Double presupuestoMax,
                         @RequestParam(required = false) Integer habitaciones,
                         @RequestParam(defaultValue = "TODOS") String perfilFamiliar,
                         @RequestParam(required = false) Integer cantidadHijos,
                         @RequestParam(required = false) Integer cantidadMascotas,
                         @RequestParam(required = false) Boolean soloVerificados,
                         @RequestParam(required = false) String regreso,
                         @RequestParam(name = "inmueble", required = false) Long inmuebleObjetivo,
                         @RequestParam(required = false) String accion,
                         @RequestParam(required = false) String msg,
                         @RequestParam(required = false) String err, HttpServletRequest solicitud, Model modelo) {
        if (!Set.of("inicio", "buscar", "publicar", "agenda", "miscitas", "admin", "login", "registro", "nosotros").contains(vista)) {
            throw ExcepcionOperacion.noEncontrado();
        }
        Usuario usuario = sesiones.actual();
        if (Set.of("publicar", "agenda", "miscitas", "admin").contains(vista) && usuario == null) {
            return "redirect:/?vista=login";
        }
        if (Set.of("publicar", "agenda").contains(vista)) { sesiones.exigirRol("PROPIETARIO"); }
        if ("admin".equals(vista)) { sesiones.exigirRol("ADMIN"); }
        modelo.addAttribute("vistaActiva", vista);
        modelo.addAttribute("usuarioActual", usuario);
        if (!modelo.containsAttribute("mensajeExito")) { modelo.addAttribute("mensajeExito", msg); }
        if (!modelo.containsAttribute("mensajeError")) { modelo.addAttribute("mensajeError", err); }
        OffsetDateTime ahora = CalendarioVisitas.ahora();
        prepararAgenda(vista, usuario, ahora, modelo);

        if ("buscar".equals(vista)) {
            List<Inmueble> publicos = catalogo.listarPublicos();
            boolean verificados = Boolean.TRUE.equals(soloVerificados);
            List<Inmueble> filtrados = catalogo.filtrar(publicos, tipoOp, zona, presupuestoMax,
                    habitaciones, perfilFamiliar, cantidadHijos, cantidadMascotas, verificados);
            modelo.addAttribute("totalInmuebles", publicos.size());
            modelo.addAttribute("tipoOpSel", tipoOp);
            modelo.addAttribute("zonaSel", zona);
            modelo.addAttribute("presupuestoSel", presupuestoMax);
            modelo.addAttribute("habitacionesSel", habitaciones);
            modelo.addAttribute("perfilSel", perfilFamiliar);
            modelo.addAttribute("hijosSel", cantidadHijos);
            modelo.addAttribute("mascotasSel", cantidadMascotas);
            modelo.addAttribute("soloVerificadosSel", verificados);
            modelo.addAttribute("urlBusqueda", RutasCatalogo.busqueda(solicitud));
            prepararBusqueda(filtrados, usuario, inmuebleObjetivo, accion, ahora, modelo);
        } else if ("inicio".equals(vista)) {
            modelo.addAttribute("inmueblesMapa", catalogo.listarPublicos().stream()
                    .filter(ServicioInmuebles::habilitadoParaVisitas)
                    .filter(inmueble -> inmueble.getLatitud() != null && inmueble.getLongitud() != null
                            && Double.isFinite(inmueble.getLatitud()) && Double.isFinite(inmueble.getLongitud()))
                    .map(DatosInmuebleVista::new).toList());
        } else if ("publicar".equals(vista) || "admin".equals(vista)) {
            List<Inmueble> visibles = inmuebles.listarParaCuenta();
            modelo.addAttribute("todosInmuebles", visibles.stream().map(DatosInmuebleVista::new).toList());
            List<ResenaVerificada> opiniones = resenas.listarPublicas();
            if ("publicar".equals(vista)) {
                Set<Long> propios = visibles.stream().map(Inmueble::getIdInmueble).collect(Collectors.toSet());
                opiniones = opiniones.stream().filter(opinion -> propios.contains(opinion.getIdInmueble())).toList();
            } else {
                modelo.addAttribute("inmueblesAcreditables", visibles.stream()
                        .filter(ServicioInmuebles::aprobado).map(DatosInmuebleVista::new).toList());
            }
            modelo.addAttribute("resenas", opiniones);
        } else if ("login".equals(vista) || "registro".equals(vista)) {
            modelo.addAttribute("regreso", RutasCatalogo.validarRegreso(regreso));
        }
        return "index";
    }

    private void prepararBusqueda(List<Inmueble> filtrados, Usuario usuario, Long objetivo, String accion,
                                 OffsetDateTime ahora, Model modelo) {
        Set<Long> calificables = usuario == null ? Set.of() : resenas.inmueblesQuePuedeCalificar(usuario.getIdUsuario());
        Map<Long, List<ServicioVisitas.TurnoDisponible>> turnos = usuario == null ? Map.of()
                : visitas.disponibilidad(filtrados, usuario.getIdUsuario(), ahora);
        modelo.addAttribute("inmuebles", filtrados.stream().map(DatosInmuebleVista::new).toList());
        modelo.addAttribute("totalFiltrados", filtrados.size());
        modelo.addAttribute("resenasPorInmueble", resenas.listarPublicas().stream()
                .filter(opinion -> opinion.getIdInmueble() != null)
                .collect(Collectors.groupingBy(ResenaVerificada::getIdInmueble)));
        modelo.addAttribute("inmueblesCalificables", calificables);
        modelo.addAttribute("turnosVisita", turnos);

        boolean mostrarFicha = objetivo != null && filtrados.stream()
                .anyMatch(inmueble -> objetivo.equals(inmueble.getIdInmueble()));
        if (mostrarFicha) {
            if ("visita".equals(accion) && turnos.containsKey(objetivo)) {
                modelo.addAttribute("modalInicial", "modalVisita" + objetivo);
                return;
            }
            boolean permiteResena = calificables.contains(objetivo) && filtrados.stream()
                    .anyMatch(inmueble -> objetivo.equals(inmueble.getIdInmueble()) && ServicioInmuebles.aprobado(inmueble));
            if ("resena".equals(accion) && permiteResena) {
                modelo.addAttribute("modalInicial", "modalResena" + objetivo);
                return;
            }
            modelo.addAttribute("modalInicial", "modalDetalle" + objetivo);
        } else if (objetivo != null) {
            modelo.addAttribute("mensajeError", "El anuncio ya no está disponible en esta búsqueda.");
        }
        if (modelo.containsAttribute("errorVisita")) {
            modelo.addAttribute("mensajeError", modelo.getAttribute("errorVisita"));
        }
        if (modelo.containsAttribute("errorResena")) {
            modelo.addAttribute("mensajeError", modelo.getAttribute("errorResena"));
        }
    }

    private void prepararAgenda(String vista, Usuario usuario, OffsetDateTime ahora, Model modelo) {
        if (usuario == null) { return; }
        Long cuenta = usuario.getIdUsuario();
        modelo.addAttribute("ahora", ahora);
        if ("miscitas".equals(vista)) {
            List<CitaVisita> propias = visitas.listarPropias();
            List<CitaVisita> activas = activas(propias, ahora);
            modelo.addAttribute("misCitasActivas", activas);
            modelo.addAttribute("misCitasHistorial", propias.stream().filter(cita -> !cita.estaActiva(ahora)).toList());
            modelo.addAttribute("cantidadCitasPropias", activas.size());
        } else {
            modelo.addAttribute("cantidadCitasPropias", visitas.contarPropiasActivas(cuenta, ahora));
        }
        if ("PROPIETARIO".equals(usuario.getRol())) {
            if ("agenda".equals(vista) || "publicar".equals(vista)) {
                List<CitaVisita> agenda = visitas.listarAgenda();
                List<CitaVisita> activas = activas(agenda, ahora);
                modelo.addAttribute("citasActivas", activas);
                modelo.addAttribute("citasHistorial", agenda.stream().filter(cita -> !cita.estaActiva(ahora)).toList());
                modelo.addAttribute("cantidadCitasAgenda", activas.size());
            } else {
                modelo.addAttribute("cantidadCitasAgenda", visitas.contarAgendaActiva(cuenta, ahora));
            }
        }
    }

    private List<CitaVisita> activas(List<CitaVisita> citas, OffsetDateTime ahora) {
        return citas.stream().filter(cita -> cita.estaActiva(ahora))
                .sorted(Comparator.comparing(CitaVisita::getInicioVisita)).toList();
    }
}
