package pe.utp.myhome.cuenta;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.Serializable;
import java.util.UUID;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.cuenta.ServicioVerificacionesCorreo.CodigoInvalido;
import pe.utp.myhome.seguridad.ServicioSesion;
import static pe.utp.myhome.cuenta.EntregaCodigoCorreo.ERROR_ENVIO;

@Controller
class ControladorIngresoCorreo {
    static final String INGRESO = "verificacionIngreso";
    static final String PANTALLA = "redirect:/login/codigo";
    private final ServicioIngresoCorreo ingreso;
    private final EntregaCodigoCorreo correo;
    private final AccesoWeb acceso;
    private final ServicioSesion sesiones;

    record Pendiente(UUID id, String destino) implements Serializable { }

    ControladorIngresoCorreo(ServicioIngresoCorreo ingreso, EntregaCodigoCorreo correo, AccesoWeb acceso, ServicioSesion sesiones) {
        this.ingreso = ingreso;
        this.correo = correo;
        this.acceso = acceso;
        this.sesiones = sesiones;
    }

    static Pendiente pendiente(HttpServletRequest solicitud) {
        var sesion = solicitud.getSession(false);
        return sesion == null ? null : (Pendiente) sesion.getAttribute(INGRESO);
    }

    @GetMapping("/login/codigo")
    public String mostrar(HttpServletRequest solicitud, HttpServletResponse respuesta, Model modelo) {
        var pendiente = pendiente(solicitud);
        if (pendiente == null || !ingreso.pendiente(pendiente.id())) { return "redirect:/?vista=login"; }
        respuesta.setHeader("Cache-Control", "no-store");
        modelo.addAttribute("vistaActiva", "codigo-ingreso");
        return "index";
    }

    @PostMapping("/login/codigo")
    public String confirmar(@RequestParam(defaultValue = "") String codigo, HttpServletRequest solicitud,
                            HttpServletResponse respuesta, RedirectAttributes redireccion) {
        var pendiente = pendiente(solicitud);
        if (pendiente == null) { return "redirect:/?vista=login"; }
        try {
            acceso.abrir(ingreso.confirmar(pendiente.id(), codigo), solicitud, respuesta);
            return "redirect:" + (pendiente.destino() == null ? sesiones.destinoInicial() : pendiente.destino());
        } catch (ExcepcionOperacion excepcion) {
            return volver(solicitud, redireccion, excepcion);
        }
    }

    @PostMapping("/login/codigo/reenviar")
    public String reenviar(HttpServletRequest solicitud, RedirectAttributes redireccion) {
        var pendiente = pendiente(solicitud);
        if (pendiente == null) { return "redirect:/?vista=login"; }
        try {
            if (correo.entregar(ingreso.reenviar(pendiente.id()))) {
                redireccion.addFlashAttribute("mensajeExito", "Enviamos un nuevo código a tu correo.");
            } else {
                redireccion.addFlashAttribute("mensajeError", ERROR_ENVIO);
            }
        } catch (ExcepcionOperacion excepcion) {
            return volver(solicitud, redireccion, excepcion);
        }
        return PANTALLA;
    }

    private String volver(HttpServletRequest solicitud, RedirectAttributes redireccion, ExcepcionOperacion excepcion) {
        redireccion.addFlashAttribute("mensajeError", excepcion.getMessage());
        if (excepcion instanceof CodigoInvalido invalido && invalido.terminado()) {
            solicitud.getSession().removeAttribute(INGRESO);
            return "redirect:/?vista=login";
        }
        return PANTALLA;
    }
}
