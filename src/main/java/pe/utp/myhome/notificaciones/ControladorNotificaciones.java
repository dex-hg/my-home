package pe.utp.myhome.notificaciones;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.FormulariosWeb;
import pe.utp.myhome.compartido.Validaciones;

@Controller
public class ControladorNotificaciones {
    private final ServicioNotificaciones notificaciones;

    public ControladorNotificaciones(ServicioNotificaciones notificaciones) { this.notificaciones = notificaciones; }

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
