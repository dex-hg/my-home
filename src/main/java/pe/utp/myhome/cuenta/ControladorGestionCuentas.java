package pe.utp.myhome.cuenta;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.UUID;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.FormulariosWeb;
import pe.utp.myhome.cuenta.ServicioGestionCuentas.Accion;
import pe.utp.myhome.cuenta.ServicioGestionCuentas.Pendiente;
import pe.utp.myhome.cuenta.ServicioVerificacionesCorreo.CodigoInvalido;
import pe.utp.myhome.cuenta.ServicioVerificacionesCorreo.Emision;
import pe.utp.myhome.seguridad.ServicioSesion;
import static pe.utp.myhome.cuenta.EntregaCodigoCorreo.ERROR_ENVIO;

@Controller
@RequestMapping("/admin/cuentas")
public class ControladorGestionCuentas {
    private static final String CUENTAS = "redirect:/?vista=admin&seccion=cuentas";
    private static final String CODIGO = "redirect:/admin/cuentas/codigo";
    private static final String ATRIBUTO = "confirmacionGestionCuentas";
    private final ServicioGestionCuentas gestion;
    private final EntregaCodigoCorreo correo;
    private final ServicioSesion sesiones;

    ControladorGestionCuentas(ServicioGestionCuentas gestion, EntregaCodigoCorreo correo, ServicioSesion sesiones) {
        this.gestion = gestion;
        this.correo = correo;
        this.sesiones = sesiones;
    }

    @PostMapping("/accion")
    public String operar(@RequestParam Long cuenta, @RequestParam Accion operacion,
                         @RequestParam(required = false) String vencimiento, @RequestParam(required = false) String motivo,
                         @RequestParam(defaultValue = "") String contrasenaActual, HttpServletRequest solicitud,
                         RedirectAttributes redireccion) {
        sesiones.exigirPrincipal();
        try {
            var inicio = gestion.iniciar(cuenta, operacion, vencimiento, motivo, contrasenaActual, pendiente(solicitud));
            if (inicio.emision() != null) {
                solicitud.getSession().setAttribute(ATRIBUTO, inicio.pendiente());
                return enviar(inicio.emision(), redireccion);
            }
            redireccion.addFlashAttribute("mensajeExito", operacion.resultado());
        } catch (ExcepcionOperacion | ConcurrencyFailureException excepcion) {
            mostrarError(solicitud, redireccion, excepcion);
        }
        return destino(cuenta);
    }

    @GetMapping("/codigo")
    public String mostrarCodigo(HttpServletRequest solicitud, HttpServletResponse respuesta, Model modelo) {
        var pendiente = pendiente(solicitud);
        var vista = gestion.pendiente(pendiente);
        if (vista == null) { return destino(pendiente == null ? null : pendiente.datos().cuenta()); }
        respuesta.setHeader("Cache-Control", "no-store");
        modelo.addAttribute("usuarioActual", sesiones.exigirPrincipal());
        modelo.addAttribute("vistaActiva", "codigo-cuentas");
        modelo.addAttribute("codigoPendiente", vista);
        modelo.addAttribute("intentoCuenta", pendiente.id());
        modelo.addAttribute("cuentaConfirmacion", pendiente.datos().cuenta());
        return "index";
    }

    @PostMapping("/codigo")
    public String confirmar(@RequestParam UUID intento, @RequestParam(defaultValue = "") String codigo,
                            HttpServletRequest solicitud, RedirectAttributes redireccion) {
        var pendiente = exigirPendiente(intento, solicitud);
        try {
            gestion.confirmar(pendiente, codigo);
            redireccion.addFlashAttribute("mensajeExito", pendiente.datos().accion().resultado());
        } catch (ExcepcionOperacion | ConcurrencyFailureException excepcion) {
            mostrarError(solicitud, redireccion, excepcion);
            if (excepcion instanceof CodigoInvalido invalido && !invalido.terminado()) { return CODIGO; }
        }
        limpiar(pendiente, solicitud);
        return destino(pendiente.datos().cuenta());
    }

    @PostMapping("/codigo/reenviar")
    public String reenviar(@RequestParam UUID intento, HttpServletRequest solicitud, RedirectAttributes redireccion) {
        var pendiente = exigirPendiente(intento, solicitud);
        try {
            return enviar(gestion.reenviar(pendiente), redireccion);
        } catch (ExcepcionOperacion | ConcurrencyFailureException excepcion) {
            mostrarError(solicitud, redireccion, excepcion);
            if (excepcion instanceof CodigoInvalido invalido && invalido.terminado()) {
                limpiar(pendiente, solicitud);
                return destino(pendiente.datos().cuenta());
            }
            return CODIGO;
        }
    }

    private Pendiente pendiente(HttpServletRequest solicitud) {
        var sesion = solicitud.getSession(false);
        return sesion == null ? null : (Pendiente) sesion.getAttribute(ATRIBUTO);
    }

    private Pendiente exigirPendiente(UUID intento, HttpServletRequest solicitud) {
        sesiones.exigirPrincipal();
        var pendiente = pendiente(solicitud);
        if (pendiente == null || !pendiente.id().equals(intento)) {
            throw ExcepcionOperacion.conflicto("La verificación cambió. Vuelve a la confirmación actual.");
        }
        return pendiente;
    }

    private void limpiar(Pendiente usado, HttpServletRequest solicitud) {
        if (usado.equals(pendiente(solicitud))) { solicitud.getSession(false).removeAttribute(ATRIBUTO); }
    }

    private String enviar(Emision emision, RedirectAttributes redireccion) {
        if (correo.entregar(emision)) { redireccion.addFlashAttribute("mensajeExito", "Enviamos un código a tu correo."); }
        else { redireccion.addFlashAttribute("mensajeError", ERROR_ENVIO); }
        return CODIGO;
    }

    private void mostrarError(HttpServletRequest solicitud, RedirectAttributes redireccion, RuntimeException excepcion) {
        if (!FormulariosWeb.solicitaPagina(solicitud)) { throw excepcion; }
        redireccion.addFlashAttribute("mensajeError", excepcion instanceof ExcepcionOperacion
                ? excepcion.getMessage() : "Los datos cambiaron durante la operación. Revisa la cuenta e inténtalo de nuevo.");
    }

    private String destino(Long cuenta) { return cuenta == null ? CUENTAS : CUENTAS + "&cuenta=" + cuenta; }
}
