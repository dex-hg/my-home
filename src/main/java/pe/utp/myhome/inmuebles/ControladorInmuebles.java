package pe.utp.myhome.inmuebles;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.validation.BindException;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.FormulariosWeb;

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

    @PostMapping("/inmuebles/reenviar")
    public String reenviar(@RequestParam Long idInmueble, @RequestParam Long versionInmueble,
                           @ModelAttribute DatosPublicacion datos, BindingResult validacion,
                           HttpServletRequest solicitud, RedirectAttributes redireccion) throws BindException {
        boolean pagina = FormulariosWeb.solicitaPagina(solicitud);
        if (validacion.hasErrors()) {
            if (!pagina) { throw new BindException(validacion); }
            return volverCorreccion(idInmueble, versionInmueble, datos, redireccion, "Revisa los importes y las cantidades del anuncio.");
        }
        try {
            inmuebles.reenviar(idInmueble, versionInmueble, datos);
            redireccion.addFlashAttribute("mensajeExito", "Corrección enviada a revisión. Las visitas canceladas conservan su estado.");
        } catch (ExcepcionOperacion excepcion) {
            if (!pagina) { throw excepcion; }
            if (excepcion.getEstado() == HttpStatus.BAD_REQUEST) {
                return volverCorreccion(idInmueble, versionInmueble, datos, redireccion, excepcion.getMessage());
            }
            redireccion.addFlashAttribute("mensajeError", excepcion.getMessage());
        }
        return "redirect:/?vista=publicar";
    }

    private String volverCorreccion(Long identificador, Long version, DatosPublicacion datos,
                                    RedirectAttributes redireccion, String mensaje) {
        redireccion.addFlashAttribute("publicacionPrevia", datos);
        redireccion.addFlashAttribute("versionCorreccionPrevia", version);
        redireccion.addFlashAttribute("mensajeError", mensaje);
        return "redirect:/?vista=publicar&editar=" + identificador;
    }

    @PostMapping("/admin/aprobar")
    public String aprobar(@RequestParam Long idInmueble, @RequestParam Long versionInmueble,
                          @RequestParam(required = false) String sello,
                          HttpServletRequest solicitud, RedirectAttributes redireccion) {
        try {
            inmuebles.aprobar(idInmueble, sello, versionInmueble);
            redireccion.addFlashAttribute("mensajeExito", "Anuncio aprobado. Ya puede recibir visitas.");
        } catch (ExcepcionOperacion excepcion) {
            if (!FormulariosWeb.solicitaPagina(solicitud)) { throw excepcion; }
            redireccion.addFlashAttribute("mensajeError", excepcion.getMessage());
        }
        return "redirect:/?vista=admin";
    }

    @PostMapping("/admin/rechazar")
    public String rechazar(@RequestParam Long idInmueble, @RequestParam Long versionInmueble,
                           @RequestParam(required = false) String motivo,
                           HttpServletRequest solicitud, RedirectAttributes redireccion) {
        try {
            inmuebles.rechazar(idInmueble, motivo, versionInmueble);
            redireccion.addFlashAttribute("mensajeExito", "Anuncio rechazado. Se guardó el motivo de la decisión.");
        } catch (ExcepcionOperacion excepcion) {
            if (!FormulariosWeb.solicitaPagina(solicitud)) { throw excepcion; }
            if (excepcion.getEstado() == HttpStatus.BAD_REQUEST && idInmueble > 0) {
                String texto = motivo == null || motivo.length() > Inmueble.LONGITUD_MOTIVO_RECHAZO ? "" : motivo;
                redireccion.addFlashAttribute("rechazoPrevio", Map.of("idInmueble", idInmueble, "motivo", texto));
            }
            redireccion.addFlashAttribute("mensajeError", excepcion.getMessage());
        }
        return "redirect:/?vista=admin";
    }

    @PostMapping("/admin/inmuebles/asignar")
    public String asignar(@RequestParam Long idInmueble, @RequestParam Long idPropietario) {
        inmuebles.asignarPropietario(idInmueble, idPropietario);
        return "redirect:/?vista=admin";
    }
}
