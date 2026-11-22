package pe.utp.myhome.notificaciones;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.FormulariosWeb;
import pe.utp.myhome.compartido.Validaciones;
import pe.utp.myhome.seguridad.ServicioSesion;

@Controller
public class ControladorNotificaciones {
    private final ServicioNotificaciones notificaciones;
    private final ServicioSesion sesiones;

    public ControladorNotificaciones(ServicioNotificaciones notificaciones, ServicioSesion sesiones) {
        this.notificaciones = notificaciones;
        this.sesiones = sesiones;
    }

    @GetMapping("/notificaciones/enlace")
    public String enlace(@RequestParam Long id, HttpServletResponse respuesta) {
        Validaciones.identificador(id);
        respuesta.setHeader("Cache-Control", "no-store");
        if (sesiones.actual() == null) { return "redirect:/?vista=login&aviso=" + id; }
        return "redirect:" + notificaciones.destinoPropio(id);
    }

    @PostMapping("/cuenta/avisos-correo")
    public String preferenciasCorreo(@RequestParam(defaultValue = "false") boolean visitas,
                                      @RequestParam(defaultValue = "false") boolean anuncios,
                                      @RequestParam(defaultValue = "false") boolean alquileres,
                                      @RequestParam(defaultValue = "false") boolean busquedas,
                                      HttpServletRequest solicitud, RedirectAttributes redireccion) {
        try {
            notificaciones.guardarPreferenciasCorreo(visitas, anuncios, alquileres, busquedas);
            redireccion.addFlashAttribute("mensajeExito", "Preferencias de correo guardadas.");
        } catch (ExcepcionOperacion excepcion) {
            if (!FormulariosWeb.solicitaPagina(solicitud)) { throw excepcion; }
            redireccion.addFlashAttribute("mensajeError", excepcion.getMessage());
        }
        return "redirect:/?vista=cuenta#avisos-correo";
    }

    @PostMapping("/notificaciones/abrir")
    public String abrir(@RequestParam Long idNotificacion, HttpServletRequest solicitud, RedirectAttributes redireccion) {
        try {
            return "redirect:" + notificaciones.abrir(idNotificacion);
        } catch (ExcepcionOperacion excepcion) {
            if (!FormulariosWeb.solicitaPagina(solicitud)) { throw excepcion; }
            redireccion.addFlashAttribute("mensajeError", excepcion.getMessage());
            return volver(false, 1);
        }
    }

    @PostMapping("/notificaciones/leer")
    public String marcarLeida(@RequestParam Long idNotificacion, @RequestParam(defaultValue = "false") boolean soloNoLeidas,
                              @RequestParam(defaultValue = "1") int pagina,
                              HttpServletRequest solicitud, RedirectAttributes redireccion) {
        try {
            Validaciones.numero(pagina, 1, 1_000_000, "página");
            notificaciones.marcarLeida(idNotificacion);
        } catch (ExcepcionOperacion excepcion) {
            if (!FormulariosWeb.solicitaPagina(solicitud)) { throw excepcion; }
            redireccion.addFlashAttribute("mensajeError", excepcion.getMessage());
            return volver(soloNoLeidas, 1);
        }
        return volver(soloNoLeidas, pagina);
    }

    @PostMapping("/notificaciones/leer-todas")
    public String marcarTodasLeidas(@RequestParam(defaultValue = "false") boolean soloNoLeidas) {
        notificaciones.marcarTodasLeidas();
        return volver(soloNoLeidas, 1);
    }

    private String volver(boolean soloNoLeidas, int pagina) {
        return "redirect:/?vista=notificaciones&soloNoLeidas=" + soloNoLeidas + "&pagina=" + pagina;
    }
}
