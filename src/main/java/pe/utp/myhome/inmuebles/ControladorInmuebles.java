package pe.utp.myhome.inmuebles;

import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.validation.BindException;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import pe.utp.myhome.archivos.CargaArchivos;
import pe.utp.myhome.archivos.PreparadorArchivos;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.FormulariosWeb;

@Controller
public class ControladorInmuebles {
    private final ServicioInmuebles inmuebles;
    private final PreparadorArchivos archivos;

    public ControladorInmuebles(ServicioInmuebles inmuebles, PreparadorArchivos archivos) {
        this.inmuebles = inmuebles;
        this.archivos = archivos;
    }

    @PostMapping("/publicar")
    public String publicar(@ModelAttribute DatosPublicacion datos, BindingResult validacion,
                           @ModelAttribute CargaArchivos carga, BindingResult validacionCarga,
                           HttpServletRequest solicitud, RedirectAttributes redireccion) throws BindException {
        boolean pagina = FormulariosWeb.solicitaPagina(solicitud);
        if (validacion.hasErrors()) {
            if (!pagina) { throw new BindException(validacion); }
            redireccion.addFlashAttribute("erroresPublicacion", erroresDeCampos(validacion));
            return volverPublicacion(datos, redireccion, mensajeDeCampos(validacion));
        }
        if (validacionCarga.hasErrors()) {
            if (!pagina) { throw new BindException(validacionCarga); }
            return volverPublicacion(datos, redireccion, "Revisa la selección de archivos del anuncio.");
        }
        try {
            Inmueble publicado = inmuebles.publicar(datos, archivos.preparar(carga));
            redireccion.addFlashAttribute("publicacionAvisada", publicado.getIdInmueble());
            redireccion.addFlashAttribute("detalleAviso", publicado.getTitulo());
        } catch (ExcepcionOperacion excepcion) {
            if (!pagina) { throw excepcion; }
            return volverPublicacion(datos, redireccion, excepcion.getMessage());
        }
        redireccion.addFlashAttribute("mensajeExito", "Propiedad enviada a revisión.");
        return "redirect:/?vista=publicar";
    }

    private String volverPublicacion(DatosPublicacion datos, RedirectAttributes redireccion, String mensaje) {
        redireccion.addFlashAttribute("publicacionPrevia", datos);
        redireccion.addFlashAttribute("mensajeError", mensaje);
        return "redirect:/?vista=publicar&nuevo=true";
    }

    @PostMapping("/inmuebles/reenviar")
    public String reenviar(@RequestParam Long idInmueble, @RequestParam Long versionInmueble,
                           @ModelAttribute DatosPublicacion datos, BindingResult validacion,
                           @ModelAttribute CargaArchivos carga, BindingResult validacionCarga,
                           HttpServletRequest solicitud, RedirectAttributes redireccion) throws BindException {
        boolean pagina = FormulariosWeb.solicitaPagina(solicitud);
        if (validacion.hasErrors()) {
            if (!pagina) { throw new BindException(validacion); }
            redireccion.addFlashAttribute("erroresPublicacion", erroresDeCampos(validacion));
            return volverCorreccion(idInmueble, versionInmueble, datos, redireccion, mensajeDeCampos(validacion));
        }
        if (validacionCarga.hasErrors()) {
            if (!pagina) { throw new BindException(validacionCarga); }
            return volverCorreccion(idInmueble, versionInmueble, datos, redireccion, "Revisa la selección de archivos del anuncio.");
        }
        try {
            inmuebles.cargarParaCorregir(idInmueble);
            inmuebles.reenviar(idInmueble, versionInmueble, datos, archivos.preparar(carga));
            redireccion.addFlashAttribute("publicacionAvisada", idInmueble);
            redireccion.addFlashAttribute("mensajeExito", "Corrección enviada a revisión. Las visitas canceladas conservan su estado.");
        } catch (ExcepcionOperacion excepcion) {
            if (!pagina) { throw excepcion; }
            if (excepcion.getEstado() == HttpStatus.BAD_REQUEST || excepcion.getEstado() == HttpStatus.SERVICE_UNAVAILABLE) {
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

    private String mensajeDeCampos(BindingResult validacion) {
        return validacion.hasFieldErrors("latitud") || validacion.hasFieldErrors("longitud")
                ? "Revisa la latitud y la longitud del inmueble." : "Revisa los importes y las cantidades del anuncio.";
    }

    private Map<String, String> erroresDeCampos(BindingResult validacion) {
        var errores = new LinkedHashMap<String, String>();
        validacion.getFieldErrors().forEach(error -> errores.putIfAbsent(error.getField(), switch (error.getField()) {
            case "latitud" -> "Ingresa una latitud válida.";
            case "longitud" -> "Ingresa una longitud válida.";
            case "precioMensualSoles" -> "Ingresa una renta mensual válida.";
            case "garantiaSoles" -> "Ingresa un importe de garantía válido.";
            case "areaM2" -> "Revisa el área del inmueble.";
            case "habitaciones" -> "Revisa la cantidad de habitaciones.";
            case "cantidadMaxHijos" -> "Revisa la cantidad máxima de hijos.";
            case "cantidadMaxMascotas" -> "Revisa la cantidad máxima de mascotas.";
            case "ficha.banos" -> "Revisa la cantidad de baños.";
            case "ficha.mantenimientoSoles" -> "Ingresa un importe de mantenimiento válido.";
            case "ficha.adelantoSoles" -> "Ingresa un importe de adelanto válido.";
            case "ficha.fechaDisponible" -> "Ingresa una fecha de mudanza válida.";
            default -> "Revisa los datos del formulario.";
        }));
        return errores;
    }

    @PostMapping("/admin/aprobar")
    public String aprobar(@RequestParam Long idInmueble, @RequestParam Long versionInmueble,
                          @RequestParam(required = false) String sello,
                          HttpServletRequest solicitud, RedirectAttributes redireccion) {
        try {
            boolean publicado = inmuebles.aprobar(idInmueble, sello, versionInmueble);
            redireccion.addFlashAttribute("publicacionAvisada", idInmueble);
            redireccion.addFlashAttribute("mensajeExito", publicado ? "Anuncio aprobado. Ya puede recibir visitas."
                    : "Anuncio aprobado. Consulta su disponibilidad y la cuenta titular para verificar si puede publicarse.");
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
            redireccion.addFlashAttribute("publicacionAvisada", idInmueble);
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
    public String asignar(@RequestParam Long idInmueble, @RequestParam Long idPropietario,
                          @RequestParam Long versionInmueble, HttpServletRequest solicitud, RedirectAttributes redireccion) {
        try {
            inmuebles.asignarPropietario(idInmueble, idPropietario, versionInmueble);
            redireccion.addFlashAttribute("publicacionAvisada", idInmueble);
            redireccion.addFlashAttribute("mensajeExito", "Propietario asignado. El anuncio quedó pendiente de revisión.");
        } catch (ExcepcionOperacion excepcion) {
            if (!FormulariosWeb.solicitaPagina(solicitud)) { throw excepcion; }
            redireccion.addFlashAttribute("mensajeError", excepcion.getMessage());
        }
        return "redirect:/?vista=admin";
    }
}
