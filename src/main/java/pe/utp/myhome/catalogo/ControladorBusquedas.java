package pe.utp.myhome.catalogo;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.FormulariosWeb;

@Controller
class ControladorBusquedas {
    private final ServicioBusquedas busquedas;

    ControladorBusquedas(ServicioBusquedas busquedas) { this.busquedas = busquedas; }

    @PostMapping("/busquedas/guardar")
    String guardar(@RequestParam(required = false) Long idBusqueda, @RequestParam(required = false) Long versionBusqueda,
                   @RequestParam String nombre, @RequestParam String ruta, @RequestParam(defaultValue = "false") boolean alertas,
                   HttpServletRequest solicitud, RedirectAttributes redireccion) {
        return ejecutar(() -> busquedas.guardar(idBusqueda, versionBusqueda, nombre, ruta, alertas),
                "Búsqueda guardada.", solicitud, redireccion);
    }

    @PostMapping("/busquedas/alertas")
    String alertas(@RequestParam Long idBusqueda, @RequestParam boolean alertas, HttpServletRequest solicitud,
                   RedirectAttributes redireccion) {
        return ejecutar(() -> busquedas.cambiarAlertas(idBusqueda, alertas),
                alertas ? "Alertas de esta búsqueda activadas." : "Alertas de esta búsqueda desactivadas.", solicitud, redireccion);
    }

    @PostMapping("/busquedas/eliminar")
    String eliminar(@RequestParam Long idBusqueda, HttpServletRequest solicitud, RedirectAttributes redireccion) {
        return ejecutar(() -> busquedas.eliminar(idBusqueda), "Búsqueda eliminada.", solicitud, redireccion);
    }

    private String ejecutar(Runnable operacion, String mensaje, HttpServletRequest solicitud, RedirectAttributes redireccion) {
        try {
            operacion.run();
            redireccion.addFlashAttribute("mensajeExito", mensaje);
        } catch (ExcepcionOperacion excepcion) {
            if (!FormulariosWeb.solicitaPagina(solicitud) || excepcion.getEstado() == HttpStatus.NOT_FOUND) { throw excepcion; }
            redireccion.addFlashAttribute("mensajeError", excepcion.getMessage());
        }
        return "redirect:/?vista=busquedas";
    }
}
