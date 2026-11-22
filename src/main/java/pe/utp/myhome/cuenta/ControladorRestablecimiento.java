package pe.utp.myhome.cuenta;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.Validaciones;
import pe.utp.myhome.correo.PlantillasCorreo;
import pe.utp.myhome.seguridad.LimiteAcceso;

@Controller
@RequestMapping("/recuperar-contrasena")
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
class ControladorRestablecimiento {
    static final String PERMISO = "permisoRestablecimiento";
    private static final String RUTA = "redirect:/recuperar-contrasena";
    private static final Duration VENTANA = Duration.ofMinutes(15);

    private final ServicioRestablecimiento restablecimiento;
    private final ProcesadorRestablecimiento procesador;
    private final PlantillasCorreo plantillas;
    private final LimiteAcceso limite = new LimiteAcceso();
    private final SecurityContextLogoutHandler cierre = new SecurityContextLogoutHandler();

    ControladorRestablecimiento(ServicioRestablecimiento restablecimiento, ProcesadorRestablecimiento procesador,
                                 PlantillasCorreo plantillas) {
        this.restablecimiento = restablecimiento;
        this.procesador = procesador;
        this.plantillas = plantillas;
    }

    @GetMapping
    String formularioSolicitud(Model modelo) { return pagina(modelo, "solicitar", "Recupera tu contraseña"); }

    @PostMapping
    String solicitar(@RequestParam(defaultValue = "") String correo, HttpServletRequest solicitud,
                     HttpServletResponse respuesta, Model modelo) {
        String normalizado;
        try {
            normalizado = Validaciones.correo(correo);
        } catch (ExcepcionOperacion excepcion) {
            respuesta.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            modelo.addAttribute("mensajeError", excepcion.getMessage());
            return formularioSolicitud(modelo);
        }
        if (limite.permitir("solicitar-ip:" + solicitud.getRemoteAddr(), 20, VENTANA)
                && limite.permitir("solicitar-correo:" + normalizado, 3, VENTANA)) {
            procesador.solicitar(normalizado);
        }
        return RUTA + "/solicitud-enviada";
    }

    @GetMapping("/solicitud-enviada")
    String solicitudEnviada(Model modelo) { return pagina(modelo, "enviada", "Revisa tu correo"); }

    @GetMapping("/enlace")
    String enlace(Model modelo) { return pagina(modelo, "enlace", "Abre tu enlace de recuperación"); }

    @PostMapping("/enlace")
    String abrirEnlace(@RequestParam(defaultValue = "") String token, HttpServletRequest solicitud,
                      HttpServletResponse respuesta) {
        if (!limite.permitir("validar-ip:" + solicitud.getRemoteAddr(), 30, VENTANA)) { return RUTA + "/enlace-invalido"; }
        Long permiso = restablecimiento.abrir(token);
        if (permiso == null) { return RUTA + "/enlace-invalido"; }
        cerrarSesion(solicitud, respuesta);
        solicitud.getSession().setAttribute(PERMISO, permiso);
        return RUTA + "/nueva";
    }

    @GetMapping("/enlace-invalido")
    String enlaceInvalido(Model modelo) { return pagina(modelo, "invalida", "Este enlace ya no está disponible"); }

    @GetMapping("/nueva")
    String formularioNueva(HttpServletRequest solicitud, Model modelo) {
        if (!restablecimiento.disponible(permiso(solicitud))) { return enlaceInvalido(modelo); }
        return pagina(modelo, "nueva", "Elige una nueva contraseña");
    }

    @PostMapping("/nueva")
    String confirmar(@RequestParam(defaultValue = "") String nueva, @RequestParam(defaultValue = "") String confirmacion,
                     HttpServletRequest solicitud, HttpServletResponse respuesta, RedirectAttributes redireccion) {
        Long permiso = permiso(solicitud);
        if (permiso == null) { return RUTA + "/enlace-invalido"; }
        if (!limite.permitir("confirmar-ip:" + solicitud.getRemoteAddr(), 20, VENTANA)
                || !limite.permitir("confirmar-enlace:" + permiso, 8, VENTANA)) {
            redireccion.addFlashAttribute("mensajeError", "Agotaste los intentos. Solicita otro enlace o espera 15 minutos.");
            return RUTA + "/nueva";
        }
        try {
            if (!restablecimiento.confirmar(permiso, nueva, confirmacion)) {
                var sesion = solicitud.getSession(false);
                if (sesion != null) { sesion.removeAttribute(PERMISO); }
                return RUTA + "/enlace-invalido";
            }
        } catch (ExcepcionOperacion excepcion) {
            redireccion.addFlashAttribute("mensajeError", excepcion.getMessage());
            return RUTA + "/nueva";
        }
        cerrarSesion(solicitud, respuesta);
        redireccion.addFlashAttribute("mensajeExito", "Tu contraseña se actualizó. Inicia sesión con la nueva contraseña.");
        return "redirect:/?vista=login";
    }

    private String pagina(Model modelo, String vista, String titulo) {
        modelo.addAttribute("vistaActiva", "recuperacion-" + vista);
        modelo.addAttribute("tituloPagina", titulo);
        modelo.addAttribute("contactoRecuperacion", plantillas.soporte());
        return "index";
    }

    private Long permiso(HttpServletRequest solicitud) {
        var sesion = solicitud.getSession(false);
        return sesion == null ? null : (Long) sesion.getAttribute(PERMISO);
    }

    private void cerrarSesion(HttpServletRequest solicitud, HttpServletResponse respuesta) {
        cierre.logout(solicitud, respuesta, SecurityContextHolder.getContext().getAuthentication());
    }
}
