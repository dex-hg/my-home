package pe.utp.myhome.controller;

import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.inmuebles.DatosInmuebleVista;
import pe.utp.myhome.inmuebles.ServicioInmuebles;
import pe.utp.myhome.model.Inmueble;
import pe.utp.myhome.model.Usuario;
import pe.utp.myhome.resenas.ServicioResenas;
import pe.utp.myhome.seguridad.ServicioSesion;
import pe.utp.myhome.service.MyHomeService;
import pe.utp.myhome.visitas.ServicioVisitas;

@Controller
public class MyHomeController {
    private final MyHomeService catalogo;
    private final ServicioInmuebles inmuebles;
    private final ServicioVisitas visitas;
    private final ServicioResenas resenas;
    private final ServicioSesion sesiones;

    public MyHomeController(MyHomeService catalogo, ServicioInmuebles inmuebles, ServicioVisitas visitas,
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
                         @RequestParam(required = false) String msg,
                         @RequestParam(required = false) String err, Model modelo) {
        if (!Set.of("inicio", "buscar", "publicar", "agenda", "miscitas", "admin", "login", "registro", "nosotros").contains(vista)) {
            throw ExcepcionOperacion.noEncontrado();
        }
        Usuario usuario = sesiones.actual();
        if (Set.of("publicar", "agenda", "miscitas", "admin").contains(vista) && usuario == null) {
            return "redirect:/?vista=login";
        }
        if (Set.of("publicar", "agenda").contains(vista)) { sesiones.exigirRol("PROPIETARIO"); }
        if ("admin".equals(vista)) { sesiones.exigirRol("ADMIN"); }
        List<Inmueble> publicos = catalogo.listarPublicos();
        List<Inmueble> filtrados = catalogo.filtrar(publicos, tipoOp, zona, presupuestoMax,
                habitaciones, perfilFamiliar, cantidadHijos, cantidadMascotas, Boolean.TRUE.equals(soloVerificados));
        List<Inmueble> visibles = Set.of("publicar", "agenda", "admin").contains(vista)
                ? inmuebles.listarParaCuenta() : publicos;
        modelo.addAttribute("vistaActiva", vista);
        modelo.addAttribute("inmuebles", filtrados.stream().map(DatosInmuebleVista::new).toList());
        modelo.addAttribute("todosInmuebles", visibles.stream().map(DatosInmuebleVista::new).toList());
        modelo.addAttribute("citas", Set.of("publicar", "agenda", "admin").contains(vista) ? visitas.listarAgenda() : List.of());
        modelo.addAttribute("misCitas", usuario == null ? List.of() : visitas.listarPropias());
        modelo.addAttribute("resenas", resenas.listarPublicas());
        modelo.addAttribute("totalInmuebles", publicos.size());
        modelo.addAttribute("totalFiltrados", filtrados.size());
        modelo.addAttribute("totalVerificados", publicos.stream().filter(ServicioInmuebles::aprobado).count());
        modelo.addAttribute("tipoOpSel", tipoOp);
        modelo.addAttribute("zonaSel", zona);
        modelo.addAttribute("presupuestoSel", presupuestoMax);
        modelo.addAttribute("habitacionesSel", habitaciones);
        modelo.addAttribute("perfilSel", perfilFamiliar);
        modelo.addAttribute("hijosSel", cantidadHijos);
        modelo.addAttribute("mascotasSel", cantidadMascotas);
        modelo.addAttribute("soloVerificadosSel", Boolean.TRUE.equals(soloVerificados));
        modelo.addAttribute("usuarioActual", usuario);
        modelo.addAttribute("mensajeExito", msg);
        modelo.addAttribute("mensajeError", err);
        return "index";
    }
}
