package pe.utp.myhome.mensajes;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import pe.utp.myhome.catalogo.RutasCatalogo;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.FormulariosWeb;

@Controller
public class ControladorChat {
    private static final String RUTA_HILO = "/mensajes/{conversacion}/hilo";
    private final ServicioChat chat;
    private final ServicioReportesChat reportes;

    ControladorChat(ServicioChat chat, ServicioReportesChat reportes) {
        this.chat = chat;
        this.reportes = reportes;
    }

    @GetMapping(RUTA_HILO)
    public String actualizar(@PathVariable Long conversacion, HttpServletResponse respuesta, Model modelo) {
        return mostrar(chat.consultar(conversacion, null), respuesta, modelo);
    }

    public record Actualizacion(boolean puedeEnviar, String anteriores, List<ServicioChat.Mensaje> mensajes) { }

    @PostMapping(path = RUTA_HILO, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public ResponseEntity<Actualizacion> registrarLectura(@PathVariable Long conversacion, @RequestParam(required = false) Long antes) {
        var hilo = chat.registrarLectura(conversacion, antes);
        String anteriores = hilo.anteriores() == null ? null : hilo.anteriores().toString();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new Actualizacion(hilo.puedeEnviar(), anteriores, hilo.mensajes()));
    }

    private String mostrar(ServicioChat.Hilo hilo, HttpServletResponse respuesta, Model modelo) {
        respuesta.setHeader("Cache-Control", "no-store");
        modelo.addAttribute("hiloChat", hilo);
        modelo.addAttribute("motivosReporteChat", reportes.motivos());
        return "fragmentos/chat-hilo :: mensajes";
    }

    @GetMapping("/mensajes/avisos/{mensaje}")
    public String abrirAviso(@PathVariable Long mensaje) {
        return "redirect:" + ServicioChat.ruta(chat.conversacionDeAviso(mensaje));
    }

    @PostMapping("/mensajes/enviar")
    public String enviar(@RequestParam(required = false) Long conversacion, @RequestParam(required = false) Long inmueble,
                         @RequestParam(required = false) String contenido, @RequestParam(required = false) String regreso,
                         HttpServletRequest solicitud,
                         RedirectAttributes redireccion) {
        try {
            return "redirect:" + enviarMensaje(conversacion, inmueble, contenido, regreso);
        } catch (ExcepcionOperacion excepcion) {
            avisarError(solicitud, redireccion, excepcion);
            if (excepcion.getEstado() == HttpStatus.TOO_MANY_REQUESTS) {
                redireccion.addFlashAttribute("borradorChat", contenido);
            }
            String destino = conversacion != null || excepcion.getEstado() == HttpStatus.CONFLICT
                    ? ServicioChat.ruta(conversacion) : ServicioChat.rutaInicio(inmueble);
            return "redirect:" + RutasCatalogo.conOrigenBusqueda(destino, regreso);
        }
    }

    public record Envio(String destino) { }

    @PostMapping(path = "/mensajes/enviar", headers = "X-MyHome-Chat=json", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public ResponseEntity<Envio> enviarDesdeChat(@RequestParam(required = false) Long conversacion,
                                                @RequestParam(required = false) Long inmueble,
                                                @RequestParam(required = false) String contenido,
                                                @RequestParam(required = false) String regreso) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new Envio(enviarMensaje(conversacion, inmueble, contenido, regreso)));
    }

    private String enviarMensaje(Long conversacion, Long inmueble, String contenido, String regreso) {
        return RutasCatalogo.conOrigenBusqueda(ServicioChat.ruta(chat.enviar(conversacion, inmueble, contenido)), regreso);
    }

    @PostMapping("/mensajes/reportar")
    public String reportar(@RequestParam Long conversacion, @RequestParam Long mensaje,
                           @RequestParam(required = false) String motivo, HttpServletRequest solicitud,
                           RedirectAttributes redireccion) {
        try {
            reportes.reportar(conversacion, mensaje, motivo);
            redireccion.addFlashAttribute("mensajeExito", "Recibimos tu reporte. La Mesa revisará el mensaje.");
        } catch (ExcepcionOperacion excepcion) {
            avisarError(solicitud, redireccion, excepcion);
        }
        return "redirect:" + ServicioChat.ruta(conversacion);
    }

    @PostMapping("/admin/reportes-chat/resolver")
    public String resolver(@RequestParam Long reporte, @RequestParam String decision, HttpServletRequest solicitud,
                           RedirectAttributes redireccion) {
        try {
            if (!"retirar".equals(decision) && !"desestimar".equals(decision)) {
                throw ExcepcionOperacion.datosInvalidos("Selecciona cómo resolver el reporte.");
            }
            boolean retirar = "retirar".equals(decision);
            reportes.resolver(reporte, retirar);
            redireccion.addFlashAttribute("mensajeExito",
                    retirar ? "Se retiró el mensaje de la conversación." : "Se desestimó el reporte.");
        } catch (ExcepcionOperacion excepcion) {
            avisarError(solicitud, redireccion, excepcion);
        }
        return "redirect:" + ServicioReportesChat.rutaMesa(reporte);
    }

    private void avisarError(HttpServletRequest solicitud, RedirectAttributes redireccion, ExcepcionOperacion excepcion) {
        if (!FormulariosWeb.solicitaPagina(solicitud)
                || excepcion.getEstado() == HttpStatus.NOT_FOUND || excepcion.getEstado() == HttpStatus.FORBIDDEN) {
            throw excepcion;
        }
        redireccion.addFlashAttribute("mensajeError", excepcion.getMessage());
    }
}
