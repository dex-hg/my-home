package pe.utp.myhome.ubicaciones;

import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.validation.BindException;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.FormulariosWeb;
import pe.utp.myhome.inmuebles.DatosUbicacion;
import pe.utp.myhome.inmuebles.ServicioUbicacionInmueble;
import pe.utp.myhome.seguridad.ServicioSesion;

@Controller
public class ControladorUbicaciones {
    private final BuscadorDirecciones buscador;
    private final ServicioUbicacionInmueble ubicaciones;
    private final ServicioSesion sesiones;

    public ControladorUbicaciones(BuscadorDirecciones buscador, ServicioUbicacionInmueble ubicaciones, ServicioSesion sesiones) {
        this.buscador = buscador;
        this.ubicaciones = ubicaciones;
        this.sesiones = sesiones;
    }

    @GetMapping("/ubicaciones/buscar")
    @ResponseBody
    public List<BuscadorDirecciones.ResultadoDireccion> buscar(@RequestParam String direccion) {
        sesiones.exigirRol("PROPIETARIO");
        return buscador.buscar(direccion);
    }

    @PostMapping("/inmuebles/ubicacion")
    public String guardar(@RequestParam Long idInmueble, @RequestParam Long versionInmueble,
                          @ModelAttribute DatosUbicacion datos, BindingResult validacion,
                          HttpServletRequest solicitud, RedirectAttributes redireccion) throws BindException {
        if (validacion.hasErrors()) {
            if (!FormulariosWeb.solicitaPagina(solicitud)) { throw new BindException(validacion); }
            redireccion.addFlashAttribute("mensajeError", "Revisa la latitud y la longitud del inmueble.");
            redireccion.addFlashAttribute("ubicacionPrevia", datos);
        } else {
            try {
                ubicaciones.actualizar(idInmueble, versionInmueble, datos);
                redireccion.addFlashAttribute("mensajeExito", "Ubicación guardada. Consulta el estado del anuncio en tus publicaciones.");
                return "redirect:/?vista=publicar";
            } catch (ExcepcionOperacion excepcion) {
                if (!FormulariosWeb.solicitaPagina(solicitud)
                        || (excepcion.getEstado() != HttpStatus.BAD_REQUEST && excepcion.getEstado() != HttpStatus.CONFLICT)) { throw excepcion; }
                redireccion.addFlashAttribute("mensajeError", excepcion.getMessage());
                if (excepcion.getEstado() == HttpStatus.BAD_REQUEST) { redireccion.addFlashAttribute("ubicacionPrevia", datos); }
            }
        }
        return "redirect:/?vista=ubicacion&inmueble=" + idInmueble;
    }
}
