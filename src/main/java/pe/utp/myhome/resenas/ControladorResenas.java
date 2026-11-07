package pe.utp.myhome.resenas;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.validation.BindException;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import pe.utp.myhome.catalogo.RutasCatalogo;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.FormulariosWeb;

@Controller
public class ControladorResenas {
    private final ServicioResenas resenas;

    public ControladorResenas(ServicioResenas resenas) { this.resenas = resenas; }

    @PostMapping("/resenas/publicar")
    public String publicar(@ModelAttribute DatosResena datos, BindingResult validacion,
                           @RequestParam(required = false) String regreso, HttpServletRequest solicitud,
                           RedirectAttributes redireccion) throws BindException {
        boolean pagina = FormulariosWeb.solicitaPagina(solicitud);
        if (validacion.hasErrors()) {
            if (!pagina) { throw new BindException(validacion); }
            return volver(datos, regreso, redireccion, "Revisa las calificaciones enviadas.");
        }
        try {
            resenas.publicar(datos);
        } catch (ExcepcionOperacion excepcion) {
            if (!pagina) { throw excepcion; }
            String mensaje = excepcion.getEstado() == HttpStatus.FORBIDDEN
                    ? "Verifica que el código corresponda a un contrato acreditado para tu cuenta y este inmueble."
                    : excepcion.getMessage();
            return volver(datos, regreso, redireccion, mensaje);
        }
        if (!pagina && regreso == null) { return "redirect:/?vista=buscar&msg=Opinion+registrada"; }
        redireccion.addFlashAttribute("mensajeExito", "Reseña publicada.");
        return "redirect:" + RutasCatalogo.retomar(regreso, datos.idInmueble(), "ficha");
    }

    private String volver(DatosResena datos, String regreso, RedirectAttributes redireccion, String mensaje) {
        redireccion.addFlashAttribute("errorResena", mensaje);
        if (datos != null) {
            redireccion.addFlashAttribute("resenaPrevia", new DatosResena(datos.idInmueble(), null,
                    datos.ptsComunicacion(), datos.ptsVeracidadFotos(), datos.ptsTratoMascotas(),
                    datos.ptsInstalaciones(), datos.ptsSeguridadRuidoSjl(), datos.ptsCumplimiento(), datos.comentario()));
        }
        return "redirect:" + RutasCatalogo.retomar(regreso, datos == null ? null : datos.idInmueble(), "resena");
    }

    @PostMapping("/admin/resenas/eliminar")
    public String moderar(@RequestParam Long idResena, RedirectAttributes redireccion) {
        resenas.moderar(idResena);
        redireccion.addFlashAttribute("mensajeExito", "Reseña retirada del catálogo.");
        return "redirect:/?vista=admin&seccion=contratos";
    }

    @PostMapping("/admin/resenas/acreditar")
    @ResponseBody
    public AcreditacionResena acreditar(@RequestParam Long idInmueble, @RequestParam Long idInquilino,
                                        @RequestParam String codigoContrato, @RequestParam String observacion) {
        return resenas.acreditar(idInmueble, idInquilino, codigoContrato, observacion);
    }

    @PostMapping("/admin/resenas/acreditar-formulario")
    public String acreditarFormulario(@RequestParam Long idInmueble, @RequestParam String correoInquilino,
                                      @RequestParam String codigoContrato, @RequestParam String observacion,
                                      RedirectAttributes redireccion) {
        try {
            resenas.acreditarPorCorreo(idInmueble, correoInquilino, codigoContrato, observacion);
            redireccion.addFlashAttribute("resultadoAcreditacion", "Contrato acreditado. La cuenta ya puede calificar el inmueble.");
        } catch (ExcepcionOperacion excepcion) {
            redireccion.addFlashAttribute("errorAcreditacion", excepcion.getMessage());
            redireccion.addFlashAttribute("acreditacionPrevia", Map.of("idInmueble", idInmueble,
                    "correo", correoInquilino, "observacion", observacion));
        }
        return "redirect:/?vista=admin&seccion=contratos#acreditar-resena";
    }
}
