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
    private static final String BUSQUEDAS = "redirect:/?vista=busquedas";
    private final ServicioBusquedas busquedas;

    ControladorBusquedas(ServicioBusquedas busquedas) { this.busquedas = busquedas; }

    @PostMapping("/busquedas/guardar")
    String guardar(@RequestParam(required = false) Long idBusqueda, @RequestParam(required = false) Long versionBusqueda,
                   @RequestParam String nombre, @RequestParam String ruta, @RequestParam(defaultValue = "false") boolean alertas,
                   @RequestParam(defaultValue = "false") boolean desdeCatalogo,
                   HttpServletRequest solicitud, RedirectAttributes redireccion) {
        try {
            var resultado = busquedas.guardar(idBusqueda, versionBusqueda, nombre, ruta, alertas, desdeCatalogo);
            if (desdeCatalogo) {
                redireccion.addFlashAttribute("regresoAlerta", RutasCatalogo.origenBusqueda(ruta));
                redireccion.addFlashAttribute("busquedaAvisada", resultado.id());
            }
            if (resultado.existente()) {
                redireccion.addFlashAttribute("mensajeBusquedaExistente", "Ya tienes una búsqueda con estos filtros. Puedes gestionar sus avisos aquí.");
            } else {
                String mensaje = idBusqueda == null && desdeCatalogo && alertas ? "Alerta creada." : "Búsqueda guardada.";
                redireccion.addFlashAttribute("mensajeExito", mensaje);
            }
        } catch (ExcepcionOperacion excepcion) {
            verificarErrorWeb(solicitud, excepcion);
            String origen = desdeCatalogo && idBusqueda == null ? RutasCatalogo.origenBusqueda(ruta) : null;
            if (origen != null) {
                redireccion.addFlashAttribute("errorAlerta", excepcion.getMessage());
                if (nombre.length() <= 80) { redireccion.addFlashAttribute("nombreAlertaPrevio", nombre); }
                if (excepcion.getEstado() == HttpStatus.BAD_REQUEST && (nombre.isBlank() || nombre.length() > 80)) {
                    redireccion.addFlashAttribute("errorNombreAlerta", "Ingresa un nombre de hasta 80 caracteres.");
                }
                return "redirect:" + RutasCatalogo.abrirAlerta(origen) + "#crear-alerta";
            }
            redireccion.addFlashAttribute("mensajeError", excepcion.getMessage());
        }
        return BUSQUEDAS;
    }

    @PostMapping("/busquedas/alertas")
    String alertas(@RequestParam Long idBusqueda, @RequestParam boolean alertas, HttpServletRequest solicitud,
                   RedirectAttributes redireccion) {
        redireccion.addFlashAttribute("busquedaAvisada", idBusqueda);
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
            verificarErrorWeb(solicitud, excepcion);
            redireccion.addFlashAttribute("mensajeError", excepcion.getMessage());
        }
        return BUSQUEDAS;
    }

    private void verificarErrorWeb(HttpServletRequest solicitud, ExcepcionOperacion excepcion) {
        if (!FormulariosWeb.solicitaPagina(solicitud) || excepcion.getEstado() == HttpStatus.NOT_FOUND) { throw excepcion; }
    }
}
