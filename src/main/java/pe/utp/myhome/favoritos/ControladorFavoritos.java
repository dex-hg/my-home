package pe.utp.myhome.favoritos;

import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import pe.utp.myhome.catalogo.RutasCatalogo;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.FormulariosWeb;
import pe.utp.myhome.seguridad.ServicioSesion;

@Controller
class ControladorFavoritos {
    private static final Logger REGISTRO = LoggerFactory.getLogger(ControladorFavoritos.class);
    private final ServicioFavoritos favoritos;
    private final ServicioSesion sesiones;

    ControladorFavoritos(ServicioFavoritos favoritos, ServicioSesion sesiones) {
        this.favoritos = favoritos;
        this.sesiones = sesiones;
    }

    @GetMapping("/favoritos/comparar.pdf")
    ResponseEntity<byte[]> descargarComparacion(@RequestParam(name = "comparar", required = false) List<Long> seleccion) {
        var tabla = new TablaComparacionFavoritos(favoritos.comparar(seleccion));
        if (!tabla.exportable()) { throw ExcepcionOperacion.datosInvalidos("Selecciona tres favoritos distintos para descargar el PDF."); }
        var exportador = PaginaDetallesComparacionPdf.Exportador.de(sesiones.exigirUsuario());
        try {
            byte[] contenido = GeneradorComparacionPdf.generar(tabla, exportador);
            String descarga = ContentDisposition.attachment().filename("comparacion-inmuebles-my-home.pdf").build().toString();
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_PDF)
                    .header(HttpHeaders.CONTENT_DISPOSITION, descarga).body(contenido);
        } catch (IOException excepcion) {
            REGISTRO.error("No se pudo generar el PDF de comparación.", excepcion);
            throw new ExcepcionOperacion(HttpStatus.SERVICE_UNAVAILABLE, "No pudimos generar el PDF. Intenta nuevamente.");
        }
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
