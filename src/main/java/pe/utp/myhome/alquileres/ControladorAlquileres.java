package pe.utp.myhome.alquileres;

import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDate;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.FormulariosWeb;

@Controller
public class ControladorAlquileres {
    private final ServicioAlquileres alquileres;

    public ControladorAlquileres(ServicioAlquileres alquileres) { this.alquileres = alquileres; }

    @PostMapping("/alquileres/proponer")
    public String proponer(@RequestParam Long idCita, @RequestParam Long versionInmueble,
                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaInicio,
                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaFin,
                           @RequestParam(required = false) String condiciones,
                           HttpServletRequest solicitud, RedirectAttributes redireccion) {
        return ejecutar(() -> alquileres.proponer(idCita, versionInmueble, new CondicionesAlquiler(fechaInicio, fechaFin, condiciones)),
                "agenda", solicitud, redireccion,
                "Propuesta enviada. El inquilino puede revisarla y responder desde Mis visitas.");
    }

    @PostMapping("/alquileres/aceptar")
    public String aceptar(@RequestParam Long idPropuesta, HttpServletRequest solicitud, RedirectAttributes redireccion) {
        return ejecutar(() -> alquileres.aceptar(idPropuesta), "miscitas", solicitud, redireccion,
                "Propuesta confirmada. Puedes consultar el registro del alquiler.");
    }

    @PostMapping("/alquileres/rechazar")
    public String rechazar(@RequestParam Long idPropuesta, HttpServletRequest solicitud, RedirectAttributes redireccion) {
        return ejecutar(() -> alquileres.rechazar(idPropuesta), "miscitas", solicitud, redireccion,
                "Propuesta rechazada. Se conserva el registro de tu respuesta.");
    }

    @PostMapping("/alquileres/retirar")
    public String retirar(@RequestParam Long idPropuesta, HttpServletRequest solicitud, RedirectAttributes redireccion) {
        return ejecutar(() -> alquileres.retirar(idPropuesta), "agenda", solicitud, redireccion,
                "Propuesta retirada. Puedes enviar otra desde el inicio de una visita confirmada.");
    }

    private String ejecutar(Runnable accion, String vista, HttpServletRequest solicitud,
                            RedirectAttributes redireccion, String confirmacion) {
        try {
            accion.run();
            redireccion.addFlashAttribute("mensajeExito", confirmacion);
        } catch (ExcepcionOperacion excepcion) {
            if (!FormulariosWeb.solicitaPagina(solicitud)) { throw excepcion; }
            redireccion.addFlashAttribute("mensajeError", excepcion.getMessage());
        } catch (DataIntegrityViolationException | OptimisticLockingFailureException | PessimisticLockingFailureException excepcion) {
            if (!FormulariosWeb.solicitaPagina(solicitud)) { throw excepcion; }
            redireccion.addFlashAttribute("mensajeError", "Los datos cambiaron. Actualiza la página antes de volver a intentarlo.");
        }
        return "redirect:/?vista=" + vista + "#propuestas-alquiler";
    }
}
