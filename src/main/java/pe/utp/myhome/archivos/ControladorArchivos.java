package pe.utp.myhome.archivos;

import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.FormulariosWeb;
import pe.utp.myhome.inmuebles.ServicioInmuebles;

@Controller
public class ControladorArchivos {
    private final ServicioArchivos archivos;
    private final ServicioInmuebles inmuebles;
    private final PreparadorArchivos preparador;

    public ControladorArchivos(ServicioArchivos archivos, ServicioInmuebles inmuebles, PreparadorArchivos preparador) {
        this.archivos = archivos;
        this.inmuebles = inmuebles;
        this.preparador = preparador;
    }

    @GetMapping("/inmuebles/{idInmueble}/sustentos/{idSustento}")
    public ResponseEntity<byte[]> sustento(@PathVariable Long idInmueble, @PathVariable Long idSustento) {
        var archivo = archivos.descargarSustento(idInmueble, idSustento);
        String descarga = ContentDisposition.attachment().filename(archivo.nombre(), StandardCharsets.UTF_8).build().toString();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, descarga)
                .body(archivo.contenido());
    }

    @GetMapping("/inmuebles/{idInmueble}/fotos/{idFoto}")
    public ResponseEntity<byte[]> foto(@PathVariable Long idInmueble, @PathVariable Long idFoto,
                                        @RequestParam(defaultValue = "false") boolean miniatura) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.IMAGE_JPEG)
                .body(archivos.descargarFoto(idInmueble, idFoto, miniatura));
    }

    @PostMapping("/inmuebles/archivos")
    public String guardar(@RequestParam Long idInmueble, @RequestParam Long versionInmueble,
                          @ModelAttribute CargaArchivos carga, BindingResult validacion,
                          HttpServletRequest solicitud, RedirectAttributes redireccion) {
        try {
            if (validacion.hasErrors()) { throw ExcepcionOperacion.datosInvalidos("Revisa la selección de archivos."); }
            inmuebles.comprobarEdicionArchivos(idInmueble, versionInmueble);
            boolean cambio = inmuebles.actualizarArchivos(idInmueble, versionInmueble, preparador.preparar(carga));
            redireccion.addFlashAttribute("mensajeExito", cambio
                    ? "Archivos guardados. El anuncio volvió a revisión." : "Los archivos del anuncio siguen igual.");
        } catch (ExcepcionOperacion excepcion) {
            if (!FormulariosWeb.solicitaPagina(solicitud)) { throw excepcion; }
            redireccion.addFlashAttribute("mensajeError", excepcion.getMessage());
        }
        return "redirect:/?vista=archivos&inmueble=" + idInmueble;
    }
}
