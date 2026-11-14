package pe.utp.myhome.visitas;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.FormulariosWeb;

@Controller
class ControladorDisponibilidad {
    private final ServicioDisponibilidad horarios;

    ControladorDisponibilidad(ServicioDisponibilidad horarios) { this.horarios = horarios; }

    @PostMapping("/visitas/disponibilidad/semana")
    public String guardarSemana(@RequestParam Long idInmueble, @RequestParam Long version,
                               @ModelAttribute DatosDisponibilidad datos, HttpServletRequest solicitud,
                               RedirectAttributes redireccion) {
        try {
            horarios.guardarSemana(idInmueble, version, datos);
            redireccion.addFlashAttribute("mensajeExito", "Horario semanal guardado.");
        } catch (ExcepcionOperacion excepcion) {
            mostrarError(solicitud, redireccion, excepcion);
            if (excepcion.getEstado() == HttpStatus.BAD_REQUEST) { redireccion.addFlashAttribute("semanaPrevia", datos); }
        }
        return "redirect:/?vista=disponibilidad&inmueble=" + idInmueble;
    }

    @PostMapping("/visitas/disponibilidad/excepcion")
    public String guardarExcepcion(@RequestParam Long idInmueble, @RequestParam Long version,
                                   @ModelAttribute DatosDisponibilidad.DatosExcepcion datos, HttpServletRequest solicitud,
                                   RedirectAttributes redireccion) {
        try {
            if ("eliminar".equals(datos.modalidad())) {
                horarios.eliminarExcepcion(idInmueble, version, datos);
                redireccion.addFlashAttribute("mensajeExito", "La fecha vuelve a usar el horario semanal.");
            } else {
                horarios.guardarExcepcion(idInmueble, version, datos);
                redireccion.addFlashAttribute("mensajeExito", "Excepción guardada.");
            }
        } catch (ExcepcionOperacion excepcion) {
            mostrarError(solicitud, redireccion, excepcion);
            if (excepcion.getEstado() == HttpStatus.BAD_REQUEST && !"eliminar".equals(datos.modalidad())) {
                redireccion.addFlashAttribute("excepcionPrevia", datos);
            }
        }
        return "redirect:/?vista=disponibilidad&inmueble=" + idInmueble + "#excepciones";
    }

    private void mostrarError(HttpServletRequest solicitud, RedirectAttributes redireccion, ExcepcionOperacion excepcion) {
        if (!FormulariosWeb.solicitaPagina(solicitud)) { throw excepcion; }
        redireccion.addFlashAttribute("mensajeError", excepcion.getMessage());
    }
}
