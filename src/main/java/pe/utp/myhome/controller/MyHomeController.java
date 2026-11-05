package pe.utp.myhome.controller;

import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import pe.utp.myhome.model.CitaVisita;
import pe.utp.myhome.model.Inmueble;
import pe.utp.myhome.model.ResenaVerificada;
import pe.utp.myhome.model.Usuario;
import pe.utp.myhome.service.MyHomeService;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Controller
public class MyHomeController {

    private final MyHomeService myHomeService;

    public MyHomeController(MyHomeService myHomeService) {
        this.myHomeService = myHomeService;
    }

    private String codificarUrl(String texto) {
        if (texto == null) {
            return "";
        }
        return URLEncoder.encode(texto, StandardCharsets.UTF_8);
    }

    @SuppressWarnings("unchecked")
    private List<Long> obtenerIdsCitasSesion(HttpSession session) {
        List<Long> ids = (List<Long>) session.getAttribute("idsCitasSesion");
        if (ids == null) {
            ids = new ArrayList<>();
            session.setAttribute("idsCitasSesion", ids);
        }
        return ids;
    }

    @GetMapping("/")
    public String inicio(@RequestParam(required = false, defaultValue = "inicio") String vista,
                         @RequestParam(required = false, defaultValue = "TODOS") String tipoOp,
                         @RequestParam(required = false, defaultValue = "TODAS") String zona,
                         @RequestParam(required = false) Double presupuestoMax,
                         @RequestParam(required = false) Integer habitaciones,
                         @RequestParam(required = false, defaultValue = "TODOS") String perfilFamiliar,
                         @RequestParam(required = false) Integer cantidadHijos,
                         @RequestParam(required = false) Integer cantidadMascotas,
                         @RequestParam(required = false) Boolean soloVerificados,
                         @RequestParam(required = false) String msg,
                         @RequestParam(required = false) String err,
                         HttpSession session,
                         Model model) {

        Usuario usuarioActual = (Usuario) session.getAttribute("usuarioActual");

        if ("publicar".equalsIgnoreCase(vista) || "agenda".equalsIgnoreCase(vista)) {
            if (usuarioActual == null || !"PROPIETARIO".equalsIgnoreCase(usuarioActual.getRol())) {
                return "redirect:/?vista=login&err=" + codificarUrl("Para acceder a este apartado debes ingresar con una cuenta con rol Propietario");
            }
        }

        if ("miscitas".equalsIgnoreCase(vista)) {
            if (usuarioActual == null) {
                return "redirect:/?vista=login&err=" + codificarUrl("Debes iniciar sesión con tu cuenta de usuario para ver o agendar citas");
            }
        }

        if ("admin".equalsIgnoreCase(vista)) {
            if (usuarioActual == null || !"ADMIN".equalsIgnoreCase(usuarioActual.getRol())) {
                return "redirect:/?vista=login&err=" + codificarUrl("Acceso restringido. Ingresa con una cuenta de Administrador");
            }
        }

        List<Inmueble> filtrados = myHomeService.filtrarCompatiblesSjl(
                tipoOp, zona, presupuestoMax, habitaciones, perfilFamiliar,
                cantidadHijos, cantidadMascotas, soloVerificados);
        List<Inmueble> todos = myHomeService.listarTodos();
        List<CitaVisita> misCitas = myHomeService.listarCitasDeUsuario(usuarioActual, obtenerIdsCitasSesion(session));

        long totalVerificados = todos.stream()
                .filter(i -> !i.getSelloVerificacion().contains("PENDIENTE"))
                .count();

        model.addAttribute("vistaActiva", vista);
        model.addAttribute("inmuebles", filtrados);
        model.addAttribute("todosInmuebles", todos);
        model.addAttribute("citas", myHomeService.listarCitas());
        model.addAttribute("misCitas", misCitas);
        model.addAttribute("resenas", myHomeService.listarResenas());
        model.addAttribute("usuarios", myHomeService.listarUsuarios());
        model.addAttribute("totalInmuebles", todos.size());
        model.addAttribute("totalFiltrados", filtrados.size());
        model.addAttribute("totalVerificados", totalVerificados);

        model.addAttribute("tipoOpSel", tipoOp);
        model.addAttribute("zonaSel", zona);
        model.addAttribute("presupuestoSel", presupuestoMax);
        model.addAttribute("habitacionesSel", habitaciones);
        model.addAttribute("perfilSel", perfilFamiliar);
        model.addAttribute("hijosSel", cantidadHijos);
        model.addAttribute("mascotasSel", cantidadMascotas);
        model.addAttribute("soloVerificadosSel", soloVerificados != null && soloVerificados);

        model.addAttribute("usuarioActual", usuarioActual);
        model.addAttribute("mensajeExito", msg);
        model.addAttribute("mensajeError", err);

        return "index";
    }

    @PostMapping("/registro")
    public String registrarCuenta(@ModelAttribute Usuario nuevo, HttpSession session) {
        if (nuevo.getDni() == null || !nuevo.getDni().matches("^[0-9]{8}$")) {
            return "redirect:/?vista=registro&err=" + codificarUrl("El DNI debe tener exactamente 8 dígitos numéricos");
        }
        if (nuevo.getCorreo() == null || !nuevo.getCorreo().contains("@")) {
            return "redirect:/?vista=registro&err=" + codificarUrl("Ingresa un correo electrónico válido con @");
        }
        if (nuevo.getPassword() == null || nuevo.getPassword().length() < 6) {
            return "redirect:/?vista=registro&err=" + codificarUrl("La contraseña debe tener al menos 6 caracteres");
        }
        if (myHomeService.existeCorreo(nuevo.getCorreo())) {
            return "redirect:/?vista=registro&err=" + codificarUrl("Ese correo electrónico ya se encuentra registrado en My Home. Inicia sesión o usa otro correo");
        }
        if (myHomeService.existeDni(nuevo.getDni())) {
            return "redirect:/?vista=registro&err=" + codificarUrl("Ese número de DNI ya se encuentra registrado en otra cuenta de My Home");
        }
        Usuario guardado = myHomeService.registrarUsuario(nuevo);
        session.setAttribute("usuarioActual", guardado);
        if ("PROPIETARIO".equalsIgnoreCase(guardado.getRol())) {
            return "redirect:/?vista=publicar&msg=" + codificarUrl("Cuenta de Propietario creada. Bienvenido(a) " + guardado.getNombreCompleto());
        }
        return "redirect:/?vista=buscar&msg=" + codificarUrl("Cuenta creada exitosamente. Bienvenido(a) " + guardado.getNombreCompleto());
    }

    @PostMapping("/login")
    public String iniciarSesion(@RequestParam String correo, @RequestParam String password, HttpSession session) {
        Optional<Usuario> opt = myHomeService.autenticarUsuario(correo, password);
        if (opt.isPresent()) {
            Usuario u = opt.get();
            session.setAttribute("usuarioActual", u);
            if ("ADMIN".equalsIgnoreCase(u.getRol())) {
                return "redirect:/?vista=admin&msg=" + codificarUrl("Bienvenido Administrador " + u.getNombreCompleto());
            } else if ("PROPIETARIO".equalsIgnoreCase(u.getRol())) {
                return "redirect:/?vista=publicar&msg=" + codificarUrl("Sesión iniciada como Propietario " + u.getNombreCompleto());
            }
            return "redirect:/?vista=buscar&msg=" + codificarUrl("Sesión iniciada como " + u.getNombreCompleto());
        }
        return "redirect:/?vista=login&err=" + codificarUrl("Credenciales incorrectas. Verifica tu correo y contraseña");
    }

    @GetMapping("/logout")
    public String cerrarSesion(HttpSession session) {
        session.invalidate();
        return "redirect:/?vista=inicio&msg=" + codificarUrl("Has cerrado sesión correctamente");
    }

    @PostMapping("/publicar")
    public String publicarInmueble(@ModelAttribute Inmueble nuevo, HttpSession session) {
        Usuario u = (Usuario) session.getAttribute("usuarioActual");
        if (u == null || !"PROPIETARIO".equalsIgnoreCase(u.getRol())) {
            return "redirect:/?vista=login&err=" + codificarUrl("Debes iniciar sesión con rol Propietario para publicar");
        }
        myHomeService.registrarInmueble(nuevo);
        return "redirect:/?vista=publicar&msg=" + codificarUrl("Propiedad registrada en " + nuevo.getZonaSjl() + " y enviada a validación documental");
    }

    @PostMapping("/admin/aprobar")
    public String aprobarExpediente(@RequestParam Long idInmueble, @RequestParam String sello, HttpSession session) {
        Usuario u = (Usuario) session.getAttribute("usuarioActual");
        if (u == null || !"ADMIN".equalsIgnoreCase(u.getRol())) {
            return "redirect:/?vista=login&err=" + codificarUrl("Solo el Administrador puede validar expedientes");
        }
        myHomeService.aprobarSelloDocumental(idInmueble, sello);
        return "redirect:/?vista=admin&msg=" + codificarUrl("Expediente actualizado con sello " + sello);
    }

    @PostMapping("/admin/rechazar")
    public String rechazarExpediente(@RequestParam Long idInmueble, HttpSession session) {
        Usuario u = (Usuario) session.getAttribute("usuarioActual");
        if (u == null || !"ADMIN".equalsIgnoreCase(u.getRol())) {
            return "redirect:/?vista=login&err=" + codificarUrl("Solo el Administrador puede rechazar expedientes");
        }
        myHomeService.eliminarInmuebleRechazado(idInmueble);
        return "redirect:/?vista=admin&msg=" + codificarUrl("Expediente rechazado y retirado del catálogo por documento inválido");
    }

    @PostMapping("/admin/resenas/eliminar")
    public String eliminarResenaFalsa(@RequestParam Long idResena, HttpSession session) {
        Usuario u = (Usuario) session.getAttribute("usuarioActual");
        if (u == null || !"ADMIN".equalsIgnoreCase(u.getRol())) {
            return "redirect:/?vista=login&err=" + codificarUrl("Solo el Administrador puede eliminar reseñas falsas");
        }
        myHomeService.eliminarResena(idResena);
        return "redirect:/?vista=admin&msg=" + codificarUrl("Reseña eliminada por moderación administrativa");
    }

    @PostMapping("/visitas/agendar")
    public String agendarVisita(@ModelAttribute CitaVisita cita,
                                @RequestParam(required = false, defaultValue = "No") String conPareja,
                                @RequestParam(required = false, defaultValue = "No") String tieneHijos,
                                @RequestParam(required = false) Integer cantidadHijosCita,
                                @RequestParam(required = false, defaultValue = "No") String tieneMascotas,
                                @RequestParam(required = false) Integer cantidadMascotasCita,
                                HttpSession session) {
        Usuario u = (Usuario) session.getAttribute("usuarioActual");
        if (u == null) {
            return "redirect:/?vista=login&err=" + codificarUrl("Para agendar una visita presencial primero debes iniciar sesión o crear tu cuenta de usuario");
        }
        Optional<Inmueble> optInm = myHomeService.buscarInmueblePorId(cita.getIdInmueble());
        if (optInm.isPresent() && optInm.get().getSelloVerificacion() != null
                && optInm.get().getSelloVerificacion().contains("PENDIENTE")) {
            return "redirect:/?vista=buscar&err=" + codificarUrl("Este inmueble aún está Pendiente de Validación por el Administrador. No se pueden agendar citas hasta su verificación");
        }
        if (myHomeService.existeCruceHorario(cita.getIdInmueble(), cita.getFechaHoraVisita())) {
            return "redirect:/?vista=buscar&err=" + codificarUrl("Cruce de horario evitado: El turno '" + cita.getFechaHoraVisita() + "' ya fue reservado por otro interesado en este inmueble. Por favor elige otro horario disponible");
        }
        if (cita.getDniInquilino() == null || !cita.getDniInquilino().matches("^[0-9]{8}$")) {
            return "redirect:/?vista=buscar&err=" + codificarUrl("El DNI debe contener exactamente 8 números");
        }
        if (cita.getTelefonoInquilino() == null || !cita.getTelefonoInquilino().matches("^[0-9]{9}$")) {
            return "redirect:/?vista=buscar&err=" + codificarUrl("El teléfono debe tener exactamente 9 dígitos numéricos");
        }

        String txtPareja = "Si".equalsIgnoreCase(conPareja) || "Sí".equalsIgnoreCase(conPareja) ? "Pareja: Sí" : "Pareja: No";
        String txtHijos = ("Si".equalsIgnoreCase(tieneHijos) || "Sí".equalsIgnoreCase(tieneHijos))
                ? "Hijos: Sí (" + (cantidadHijosCita != null && cantidadHijosCita > 0 ? cantidadHijosCita : 1) + ")"
                : "Hijos: No";
        String txtMascotas = ("Si".equalsIgnoreCase(tieneMascotas) || "Sí".equalsIgnoreCase(tieneMascotas))
                ? "Mascotas: Sí (" + (cantidadMascotasCita != null && cantidadMascotasCita > 0 ? cantidadMascotasCita : 1) + ")"
                : "Mascotas: No";

        cita.setDetalleMascotaInquilino(txtPareja + " | " + txtHijos + " | " + txtMascotas);

        if (u.getCorreo() != null) {
            cita.setCorreoInquilino(u.getCorreo());
        }

        CitaVisita guardada = myHomeService.agendarVisitaSinCruce(cita);
        obtenerIdsCitasSesion(session).add(guardada.getIdCita());

        return "redirect:/?vista=miscitas&msg=" + codificarUrl("Visita presencial confirmada sin cruce de horario para " + cita.getTituloInmueble());
    }

    @RequestMapping(value = "/visitas/cancelar", method = {RequestMethod.GET, RequestMethod.POST})
    public String cancelarVisita(@RequestParam(required = false) Long idCita,
                                 @RequestParam(required = false, defaultValue = "miscitas") String origen,
                                 HttpSession session) {
        Usuario u = (Usuario) session.getAttribute("usuarioActual");
        if (u == null) {
            return "redirect:/?vista=login&err=" + codificarUrl("Debes iniciar sesión para gestionar citas");
        }
        if (idCita != null) {
            myHomeService.cancelarCita(idCita);
            obtenerIdsCitasSesion(session).remove(idCita);
        }
        String vistaDestino = "agenda".equalsIgnoreCase(origen) ? "agenda" : "miscitas";
        return "redirect:/?vista=" + vistaDestino + "&msg=" + codificarUrl("Cita cancelada correctamente y horario liberado");
    }

    @PostMapping("/resenas/publicar")
    public String publicarResena(@ModelAttribute ResenaVerificada resena, HttpSession session) {
        Usuario u = (Usuario) session.getAttribute("usuarioActual");
        if (u == null) {
            return "redirect:/?vista=login&err=" + codificarUrl("Para calificar un inmueble primero debes iniciar sesión con tu cuenta de usuario");
        }
        Optional<Inmueble> optInm = myHomeService.buscarInmueblePorId(resena.getIdInmueble());
        if (optInm.isPresent() && optInm.get().getSelloVerificacion() != null
                && optInm.get().getSelloVerificacion().contains("PENDIENTE")) {
            return "redirect:/?vista=buscar&err=" + codificarUrl("No se puede calificar un inmueble que aún está Pendiente de Validación");
        }
        myHomeService.publicarResenaVerificada(resena);
        return "redirect:/?vista=buscar&msg=" + codificarUrl("Reseña verificada registrada exitosamente");
    }
}
