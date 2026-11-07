package pe.utp.myhome.inmuebles;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Controller;
import org.springframework.validation.BindException;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.FormulariosWeb;
import pe.utp.myhome.compartido.Validaciones;

@Controller
public class ControladorInmuebles {
    private final ServicioInmuebles inmuebles;

    public ControladorInmuebles(ServicioInmuebles inmuebles) { this.inmuebles = inmuebles; }

    @PostMapping("/publicar")
    public String publicar(@ModelAttribute DatosPublicacion datos, BindingResult validacion,
                           HttpServletRequest solicitud, RedirectAttributes redireccion) throws BindException {
        boolean pagina = FormulariosWeb.solicitaPagina(solicitud);
        if (validacion.hasErrors()) {
            if (!pagina) { throw new BindException(validacion); }
            return volverPublicacion(datos, redireccion, "Revisa los importes y las cantidades del anuncio.");
        }
        try {
            inmuebles.publicar(datos);
        } catch (ExcepcionOperacion excepcion) {
            if (!pagina) { throw excepcion; }
            return volverPublicacion(datos, redireccion, excepcion.getMessage());
        }
        return "redirect:/?vista=publicar&msg=Propiedad+enviada+a+revision";
    }

    private String volverPublicacion(DatosPublicacion datos, RedirectAttributes redireccion, String mensaje) {
        redireccion.addFlashAttribute("publicacionPrevia", datos);
        redireccion.addFlashAttribute("mensajeError", mensaje);
        return "redirect:/?vista=publicar";
    }

    @PostMapping("/admin/aprobar")
    public String aprobar(@RequestParam Long idInmueble, @RequestParam String sello,
                          HttpServletRequest solicitud, RedirectAttributes redireccion) {
        try {
            Validaciones.opcion(sello, ServicioInmuebles.SELLOS_APROBADOS, "sello");
            inmuebles.decidir(idInmueble, sello);
            redireccion.addFlashAttribute("mensajeExito", "Anuncio aprobado.");
        } catch (ExcepcionOperacion excepcion) {
            if (!FormulariosWeb.solicitaPagina(solicitud)) { throw excepcion; }
            redireccion.addFlashAttribute("mensajeError", excepcion.getMessage());
        }
        return "redirect:/?vista=admin";
    }

    @PostMapping("/admin/rechazar")
    public String rechazar(@RequestParam Long idInmueble, RedirectAttributes redireccion) {
        inmuebles.decidir(idInmueble, "RECHAZADO");
        redireccion.addFlashAttribute("mensajeExito", "Anuncio retirado del catálogo y de la agenda de próximas visitas.");
        return "redirect:/?vista=admin";
    }

    @PostMapping("/admin/inmuebles/asignar")
    public String asignar(@RequestParam Long idInmueble, @RequestParam Long idPropietario) {
        inmuebles.asignarPropietario(idInmueble, idPropietario);
        return "redirect:/?vista=admin";
    }
}
