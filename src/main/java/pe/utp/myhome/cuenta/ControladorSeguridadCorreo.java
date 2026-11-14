package pe.utp.myhome.cuenta;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.cuenta.ServicioVerificacionesCorreo.CodigoInvalido;
import pe.utp.myhome.cuenta.ServicioVerificacionesCorreo.Emision;
import pe.utp.myhome.seguridad.ServicioSesion;
import static pe.utp.myhome.cuenta.EntregaCodigoCorreo.ERROR_ENVIO;

@Controller
class ControladorSeguridadCorreo {
    static final String OPERACION = "verificacionSeguridad";
    private static final String CUENTA = "redirect:/?vista=cuenta#seguridad";
    private static final String PANTALLA = "redirect:/cuenta/seguridad/codigo";
    private final ServicioSeguridadCorreo seguridad;
    private final EntregaCodigoCorreo correo;
    private final ServicioSesion sesiones;

    ControladorSeguridadCorreo(ServicioSeguridadCorreo seguridad, EntregaCodigoCorreo correo, ServicioSesion sesiones) {
        this.seguridad = seguridad;
        this.correo = correo;
        this.sesiones = sesiones;
    }

    @PostMapping("/cuenta/seguridad/codigo/iniciar")
    public String iniciar(@RequestParam String accion, @RequestParam(defaultValue = "") String actual,
                          @RequestParam(defaultValue = "") String nuevoCorreo, HttpServletRequest solicitud,
                          RedirectAttributes redireccion) {
        try {
            var emision = seguridad.iniciar(pendiente(solicitud), accion, actual, nuevoCorreo);
            enviar(solicitud, redireccion, emision, "Enviamos un código a tu correo.");
            return PANTALLA;
        } catch (ExcepcionOperacion excepcion) {
            redireccion.addFlashAttribute("mensajeError", excepcion.getMessage());
            return CUENTA;
        }
    }

    @GetMapping("/cuenta/seguridad/codigo")
    public String mostrar(HttpServletRequest solicitud, HttpServletResponse respuesta, Model modelo) {
        var pendiente = seguridad.pendiente(pendiente(solicitud));
        if (pendiente == null) { return CUENTA; }
        respuesta.setHeader("Cache-Control", "no-store");
        modelo.addAttribute("vistaActiva", "codigo-seguridad");
        modelo.addAttribute("codigoPendiente", pendiente);
        modelo.addAttribute("usuarioActual", sesiones.exigirUsuario());
        return "index";
    }

    @PostMapping("/cuenta/seguridad/codigo")
    public String confirmar(@RequestParam(defaultValue = "") String codigo, HttpServletRequest solicitud,
                            HttpServletResponse respuesta, RedirectAttributes redireccion) {
        try {
            var decision = seguridad.confirmar(pendiente(solicitud), codigo);
            if (decision.siguiente() != null) {
                enviar(solicitud, redireccion, decision.siguiente(), decision.mensaje());
                return PANTALLA;
            }
            limpiar(solicitud);
            redireccion.addFlashAttribute("mensajeExito", decision.mensaje());
            if (decision.cerrarSesion()) {
                new SecurityContextLogoutHandler().logout(solicitud, respuesta, null);
                return "redirect:/?vista=login";
            }
            return CUENTA;
        } catch (ExcepcionOperacion excepcion) {
            return volver(solicitud, redireccion, excepcion);
        } catch (DataIntegrityViolationException excepcion) {
            redireccion.addFlashAttribute("mensajeError", "El nuevo correo ya está en uso. Vuelve a iniciar el cambio con otra dirección.");
            limpiar(solicitud);
            return CUENTA;
        }
    }

    @PostMapping("/cuenta/seguridad/codigo/reenviar")
    public String reenviar(HttpServletRequest solicitud, RedirectAttributes redireccion) {
        try {
            enviar(solicitud, redireccion, seguridad.reenviar(pendiente(solicitud)), "Enviamos un nuevo código a tu correo.");
            return PANTALLA;
        } catch (ExcepcionOperacion excepcion) {
            return volver(solicitud, redireccion, excepcion);
        }
    }

    private UUID pendiente(HttpServletRequest solicitud) {
        var sesion = solicitud.getSession(false);
        return sesion == null ? null : (UUID) sesion.getAttribute(OPERACION);
    }

    private void enviar(HttpServletRequest solicitud, RedirectAttributes redireccion, Emision emision, String mensaje) {
        solicitud.getSession().setAttribute(OPERACION, emision.id());
        if (correo.entregar(emision)) { redireccion.addFlashAttribute("mensajeExito", mensaje); }
        else { redireccion.addFlashAttribute("mensajeError", ERROR_ENVIO); }
    }

    private String volver(HttpServletRequest solicitud, RedirectAttributes redireccion, ExcepcionOperacion excepcion) {
        redireccion.addFlashAttribute("mensajeError", excepcion.getMessage());
        if (excepcion instanceof CodigoInvalido invalido && invalido.terminado()) {
            limpiar(solicitud);
            return CUENTA;
        }
        return PANTALLA;
    }

    private void limpiar(HttpServletRequest solicitud) {
        HttpSession sesion = solicitud.getSession(false);
        if (sesion != null) { sesion.removeAttribute(OPERACION); }
    }
}
