package pe.utp.myhome.favoritos;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import pe.utp.myhome.catalogo.RutasCatalogo;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.FormulariosWeb;
import pe.utp.myhome.seguridad.ServicioSesion;

@Controller
class ControladorFavoritos {
    private final ServicioFavoritos favoritos;
    private final ServicioSesion sesiones;

    ControladorFavoritos(ServicioFavoritos favoritos, ServicioSesion sesiones) {
        this.favoritos = favoritos;
        this.sesiones = sesiones;
    }

    @PostMapping("/favoritos/cambiar")
    String cambiar(@RequestParam Long idInmueble, @RequestParam boolean guardar, @RequestParam(required = false) String regreso,
                   HttpServletRequest solicitud, RedirectAttributes redireccion) {
        String destino = RutasCatalogo.validarRegreso(regreso);
        if (sesiones.actual() == null) {
            if (destino != null) { redireccion.addAttribute("regreso", destino); }
            return "redirect:/?vista=login";
        }
        try {
            if (guardar) { favoritos.guardar(idInmueble); }
            else { favoritos.quitar(idInmueble); }
            redireccion.addFlashAttribute("mensajeExito", guardar ? "Anuncio guardado en Favoritos." : "Anuncio quitado de Favoritos.");
        } catch (ExcepcionOperacion excepcion) {
            if (!FormulariosWeb.solicitaPagina(solicitud)) { throw excepcion; }
            redireccion.addFlashAttribute("mensajeError", excepcion.getMessage());
        }
        if (destino != null) { redireccion.addFlashAttribute("favoritoOrigen", idInmueble); }
        return "redirect:" + (destino == null ? "/?vista=favoritos" : destino);
    }
}
