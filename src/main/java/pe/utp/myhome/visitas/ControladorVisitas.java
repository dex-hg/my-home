package pe.utp.myhome.visitas;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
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
            if (validacion.hasFieldErrors("cantidadHijosCita")) {
                redireccion.addFlashAttribute("errorHijosVisita", "Selecciona una cantidad de hijos disponible.");
            }
            if (validacion.hasFieldErrors("cantidadMascotasCita")) {
                redireccion.addFlashAttribute("errorMascotasVisita", "Selecciona una cantidad de mascotas disponible.");
            }
            return volver(datos, regreso, redireccion, "Revisa la fecha y las cantidades de la visita.");
        }
        CitaVisita cita;
        try {
            cita = visitas.reservar(datos);
        } catch (ExcepcionOperacion excepcion) {
            if (!pagina) { throw excepcion; }
            if (excepcion.getEstado() == HttpStatus.BAD_REQUEST
                    && (datos.telefonoInquilino() == null || !datos.telefonoInquilino().strip().matches("[0-9]{9}"))) {
                redireccion.addFlashAttribute("errorTelefonoVisita", "Ingresa un teléfono de nueve dígitos.");
                return volver(datos, regreso, redireccion, "Revisa el teléfono de contacto.");
            }
            return volver(datos, regreso, redireccion, excepcion.getMessage());
        } catch (DataIntegrityViolationException excepcion) {
            if (!pagina) { throw excepcion; }
            return volver(datos, regreso, redireccion, "La disponibilidad cambió. Elige otro horario.");
        }
        redireccion.addFlashAttribute("mensajeExito", "Visita confirmada.");
        redireccion.addFlashAttribute("detalleAviso", cita.getTituloInmueble() + " · " + cita.getHorarioVisible() + " (Lima)");
        redireccion.addFlashAttribute("visitaAvisada", cita.getIdCita());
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
        redireccion.addFlashAttribute("visitaAvisada", idCita);
        return destino;
    }
}
