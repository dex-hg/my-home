package pe.utp.myhome.inmuebles;

import jakarta.servlet.http.HttpServletRequest;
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
import pe.utp.myhome.inmuebles.ServicioFichaVivienda.Edicion;

@Controller
class ControladorFichaVivienda {
    private final ServicioFichaVivienda fichas;

    ControladorFichaVivienda(ServicioFichaVivienda fichas) { this.fichas = fichas; }

    @PostMapping("/inmuebles/datos-ficha")
    String guardar(@RequestParam Long idInmueble, @RequestParam Long versionInmueble,
                   @ModelAttribute Edicion datos, BindingResult validacion,
                   HttpServletRequest solicitud, RedirectAttributes redireccion) throws BindException {
        boolean pagina = FormulariosWeb.solicitaPagina(solicitud);
        if (validacion.hasErrors()) {
            if (!pagina) { throw new BindException(validacion); }
            return volver(idInmueble, versionInmueble, datos, "Revisa los importes, medidas y la fecha de mudanza.", redireccion);
        }
        try {
            boolean revision = fichas.actualizar(idInmueble, versionInmueble, datos);
            redireccion.addFlashAttribute("mensajeExito", revision ? "Ficha actualizada y enviada a la Mesa de Validación." : "Ficha actualizada.");
        } catch (ExcepcionOperacion excepcion) {
            if (!pagina || excepcion.getEstado() == HttpStatus.NOT_FOUND) { throw excepcion; }
            if (excepcion.getEstado() == HttpStatus.BAD_REQUEST) {
                return volver(idInmueble, versionInmueble, datos, excepcion.getMessage(), redireccion);
            }
            redireccion.addFlashAttribute("mensajeError", excepcion.getMessage());
        }
        return "redirect:/?vista=publicar";
    }

    private String volver(Long id, Long version, Edicion datos, String mensaje, RedirectAttributes redireccion) {
        redireccion.addFlashAttribute("editorFicha", datos);
        redireccion.addFlashAttribute("versionFichaPrevia", version);
        redireccion.addFlashAttribute("mensajeError", mensaje);
        return "redirect:/?vista=datos-anuncio&inmueble=" + id;
    }
}
