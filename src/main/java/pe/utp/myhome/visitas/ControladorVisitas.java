package pe.utp.myhome.visitas;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Controller;
import org.springframework.validation.BindException;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import pe.utp.myhome.catalogo.RutasCatalogo;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.FormulariosWeb;

@Controller
public class ControladorVisitas {
    private final ServicioVisitas visitas;

    public ControladorVisitas(ServicioVisitas visitas) { this.visitas = visitas; }

    @PostMapping("/visitas/agendar")
    public String reservar(@ModelAttribute DatosReserva datos, BindingResult validacion,
                           @RequestParam(required = false) String regreso, HttpServletRequest solicitud,
                           RedirectAttributes redireccion) throws BindException {
        boolean pagina = FormulariosWeb.solicitaPagina(solicitud);
        if (validacion.hasErrors()) {
            if (!pagina) { throw new BindException(validacion); }
            return volver(datos, regreso, redireccion, "Revisa la fecha y las cantidades de la visita.");
        }
        try {
            visitas.reservar(datos);
        } catch (ExcepcionOperacion excepcion) {
            if (!pagina) { throw excepcion; }
            return volver(datos, regreso, redireccion, excepcion.getMessage());
        } catch (DataIntegrityViolationException excepcion) {
            if (!pagina) { throw excepcion; }
            return volver(datos, regreso, redireccion, "La disponibilidad cambió. Elige otro horario.");
        }
        redireccion.addFlashAttribute("mensajeExito", "Visita confirmada.");
        return "redirect:/?vista=miscitas";
    }

    private String volver(DatosReserva datos, String regreso, RedirectAttributes redireccion, String mensaje) {
        redireccion.addFlashAttribute("errorVisita", mensaje);
        redireccion.addFlashAttribute("datosVisita", datos);
        return "redirect:" + RutasCatalogo.retomar(regreso, datos == null ? null : datos.idInmueble(), "visita");
    }

    @PostMapping("/visitas/cancelar")
    public String cancelar(@RequestParam Long idCita,
                           @RequestParam(defaultValue = "miscitas") String origen, HttpServletRequest solicitud,
                           RedirectAttributes redireccion) {
        String destino = "redirect:/?vista=" + ("agenda".equals(origen) ? "agenda" : "miscitas");
        try {
            visitas.cancelar(idCita);
        } catch (ExcepcionOperacion excepcion) {
            if (!FormulariosWeb.solicitaPagina(solicitud)) { throw excepcion; }
            redireccion.addFlashAttribute("mensajeError", excepcion.getMessage());
            return destino;
        }
        redireccion.addFlashAttribute("mensajeExito", "Visita cancelada.");
        return destino;
    }
}
