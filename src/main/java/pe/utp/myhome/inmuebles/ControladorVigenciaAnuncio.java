package pe.utp.myhome.inmuebles;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.FormulariosWeb;
import pe.utp.myhome.inmuebles.ServicioVigenciaAnuncio.Operacion;

@Controller
class ControladorVigenciaAnuncio {
    private final ServicioVigenciaAnuncio vigencia;

    ControladorVigenciaAnuncio(ServicioVigenciaAnuncio vigencia) { this.vigencia = vigencia; }

    @PostMapping("/inmuebles/vigencia")
    String cambiar(@RequestParam Long idInmueble, @RequestParam Long versionInmueble, @RequestParam Operacion operacion,
                   @RequestParam(required = false) String regreso, HttpServletRequest solicitud, RedirectAttributes redireccion) {
        try {
            vigencia.registrar(idInmueble, versionInmueble, operacion);
            redireccion.addFlashAttribute("mensajeExito", operacion.mensaje);
        } catch (ExcepcionOperacion excepcion) {
            if (!FormulariosWeb.solicitaPagina(solicitud)) { throw excepcion; }
            redireccion.addFlashAttribute("mensajeError", excepcion.getMessage());
        }
        return "panel".equals(regreso) ? "redirect:/?vista=panel#titulo-publicaciones-panel"
                : "redirect:/?vista=publicar#publicacion-" + idInmueble;
    }
}
