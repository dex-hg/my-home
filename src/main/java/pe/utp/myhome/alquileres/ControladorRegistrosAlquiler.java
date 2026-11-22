package pe.utp.myhome.alquileres;

import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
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
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import pe.utp.myhome.archivos.PreparadorArchivos;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.FormulariosWeb;

@Controller
class ControladorRegistrosAlquiler {
    private final ServicioRegistrosAlquiler alquileres;
    private final PreparadorArchivos archivos;

    ControladorRegistrosAlquiler(ServicioRegistrosAlquiler alquileres, PreparadorArchivos archivos) {
        this.alquileres = alquileres;
        this.archivos = archivos;
    }

    @GetMapping("/alquileres/contrato")
    ResponseEntity<byte[]> descargar(@RequestParam Long idPropuesta, @RequestParam Long idContrato) {
        var archivo = alquileres.descargar(idPropuesta, idContrato);
        var disposicion = ContentDisposition.attachment().filename(archivo.nombre(), StandardCharsets.UTF_8).build();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposicion.toString()).body(archivo.contenido());
    }

    @PostMapping(path = "/alquileres/contratos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    String adjuntar(@RequestParam Long idPropuesta, @RequestParam MultipartFile contrato,
                    HttpServletRequest solicitud, RedirectAttributes redireccion) {
        return ejecutar(idPropuesta, () -> {
            alquileres.comprobarAcceso(idPropuesta);
            alquileres.adjuntar(idPropuesta, archivos.prepararContrato(contrato));
        }, "Contrato adjunto al registro privado.", solicitud, redireccion);
    }

    @PostMapping("/alquileres/fechas")
    String completarFechas(@RequestParam Long idPropuesta,
                           @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaInicio,
                           @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaFin,
                           HttpServletRequest solicitud, RedirectAttributes redireccion) {
        return ejecutar(idPropuesta, () -> alquileres.completarFechas(idPropuesta, fechaInicio, fechaFin),
                "Fechas del alquiler registradas.", solicitud, redireccion);
    }

    @PostMapping("/alquileres/finalizar")
    String finalizar(@RequestParam Long idPropuesta, HttpServletRequest solicitud, RedirectAttributes redireccion) {
        return ejecutar(idPropuesta, () -> alquileres.finalizar(idPropuesta),
                "Alquiler finalizado. El anuncio está en pausa.", solicitud, redireccion);
    }

    private String ejecutar(Long propuesta, Runnable operacion, String mensaje, HttpServletRequest solicitud,
                            RedirectAttributes redireccion) {
        try {
            operacion.run();
            redireccion.addFlashAttribute("mensajeExito", mensaje);
        } catch (ExcepcionOperacion excepcion) {
            if (!FormulariosWeb.solicitaPagina(solicitud) || excepcion.getEstado() == HttpStatus.NOT_FOUND) { throw excepcion; }
            redireccion.addFlashAttribute("mensajeError", excepcion.getMessage());
        }
        return "redirect:/?vista=alquiler&propuesta=" + propuesta;
    }
}
