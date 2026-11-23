package pe.utp.myhome.cuenta;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.cuenta.ServicioVerificacionesCorreo.CodigoInvalido;
import pe.utp.myhome.cuenta.ServicioVerificacionesCorreo.Emision;
import pe.utp.myhome.seguridad.LimiteAcceso;
import pe.utp.myhome.seguridad.ServicioSesion;
import static pe.utp.myhome.cuenta.AccesoWeb.CONFIRMACION_ADMIN;
import static pe.utp.myhome.cuenta.EntregaCodigoCorreo.ERROR_ENVIO;

@Controller
public class ControladorAccesos {
    private static final String ACCESOS = "redirect:/?vista=admin&seccion=accesos";
    private static final String CODIGO_ADMIN = "redirect:/admin/invitaciones/codigo";
    private final ServicioInvitaciones invitaciones;
    private final ServicioPerfil perfiles;
    private final LimiteAcceso limite;
    private final EntregaCodigoCorreo correoTransaccional;
    private final ServicioSesion sesiones;

    public ControladorAccesos(ServicioInvitaciones invitaciones, ServicioPerfil perfiles, LimiteAcceso limite,
                              EntregaCodigoCorreo correoTransaccional, ServicioSesion sesiones) {
        this.invitaciones = invitaciones;
        this.perfiles = perfiles;
        this.limite = limite;
        this.correoTransaccional = correoTransaccional;
        this.sesiones = sesiones;
    }

    @PostMapping("/admin/invitaciones")
    public String invitar(@RequestParam(defaultValue = "") String correo,
                          @RequestParam(defaultValue = "") String contrasenaActual, HttpServletRequest solicitud,
                          RedirectAttributes redireccion) {
        sesiones.exigirPrincipal();
        try {
            var operacion = invitaciones.crear(correo, contrasenaActual, pendiente(solicitud));
            if (operacion.codigo() != null) { return enviar(operacion.codigo(), solicitud, redireccion); }
            registrarResultado(operacion.creada(), redireccion);
        } catch (ExcepcionOperacion excepcion) {
            redireccion.addFlashAttribute("mensajeError", excepcion.getMessage());
        } catch (DataIntegrityViolationException excepcion) {
            redireccion.addFlashAttribute("mensajeError", "No pudimos generar la invitación. Revisa el correo e inténtalo otra vez.");
        }
        return ACCESOS;
    }

    @PostMapping("/admin/invitaciones/revocar")
    public String revocar(@RequestParam Long idInvitacion, @RequestParam(defaultValue = "") String contrasenaActual,
                          HttpServletRequest solicitud, RedirectAttributes redireccion) {
        sesiones.exigirPrincipal();
        try {
            var operacion = invitaciones.revocar(idInvitacion, contrasenaActual, pendiente(solicitud));
            if (operacion.codigo() != null) { return enviar(operacion.codigo(), solicitud, redireccion); }
            registrarResultado(null, redireccion);
        } catch (ExcepcionOperacion excepcion) {
            redireccion.addFlashAttribute("mensajeError", excepcion.getMessage());
        }
        return ACCESOS;
    }

    @GetMapping("/admin/invitaciones/codigo")
    public String mostrarCodigo(HttpServletRequest solicitud, HttpServletResponse respuesta, Model modelo) {
        var pendiente = invitaciones.pendiente(pendiente(solicitud));
        if (pendiente == null) { return ACCESOS; }
        respuesta.setHeader("Cache-Control", "no-store");
        modelo.addAttribute("vistaActiva", "codigo-invitacion");
        modelo.addAttribute("codigoPendiente", pendiente);
        modelo.addAttribute("usuarioActual", sesiones.exigirUsuario());
        return "index";
    }

    @PostMapping("/admin/invitaciones/codigo")
    public String confirmarCodigo(@RequestParam(defaultValue = "") String codigo, HttpServletRequest solicitud,
                                   RedirectAttributes redireccion) {
        sesiones.exigirPrincipal();
        try {
            registrarResultado(invitaciones.confirmar(pendiente(solicitud), codigo), redireccion);
        } catch (CodigoInvalido excepcion) {
            if (!excepcion.terminado()) {
                redireccion.addFlashAttribute("mensajeError", excepcion.getMessage());
                return CODIGO_ADMIN;
            }
            redireccion.addFlashAttribute("mensajeError", excepcion.getMessage());
        } catch (ExcepcionOperacion | DataIntegrityViolationException excepcion) {
            redireccion.addFlashAttribute("mensajeError", excepcion instanceof ExcepcionOperacion operacion
                    ? operacion.getMessage() : "La invitación cambió. Vuelve a iniciar la operación.");
        }
        limpiarPendiente(solicitud);
        return ACCESOS;
    }

    @PostMapping("/admin/invitaciones/codigo/reenviar")
    public String reenviarCodigo(HttpServletRequest solicitud, RedirectAttributes redireccion) {
        sesiones.exigirPrincipal();
        try {
            return enviar(invitaciones.reenviar(pendiente(solicitud)), solicitud, redireccion);
        } catch (ExcepcionOperacion excepcion) {
            redireccion.addFlashAttribute("mensajeError", excepcion.getMessage());
            if (excepcion instanceof CodigoInvalido invalido && invalido.terminado()) {
                limpiarPendiente(solicitud);
                return ACCESOS;
            }
            return CODIGO_ADMIN;
        }
    }

    private void limpiarPendiente(HttpServletRequest solicitud) {
        var sesion = solicitud.getSession(false);
        if (sesion != null) { sesion.removeAttribute(CONFIRMACION_ADMIN); }
    }

    private UUID pendiente(HttpServletRequest solicitud) {
        var sesion = solicitud.getSession(false);
        return sesion == null ? null : (UUID) sesion.getAttribute(CONFIRMACION_ADMIN);
    }

    private String enviar(Emision emision, HttpServletRequest solicitud, RedirectAttributes redireccion) {
        solicitud.getSession().setAttribute(CONFIRMACION_ADMIN, emision.id());
        if (correoTransaccional.entregar(emision)) { redireccion.addFlashAttribute("mensajeExito", "Enviamos un código a tu correo."); }
        else { redireccion.addFlashAttribute("mensajeError", ERROR_ENVIO); }
        return CODIGO_ADMIN;
    }

    private void registrarResultado(ServicioInvitaciones.InvitacionCreada creada, RedirectAttributes redireccion) {
        if (creada == null) { redireccion.addFlashAttribute("mensajeExito", "Invitación revocada."); }
        else { redireccion.addFlashAttribute("invitacionCreada", creada); }
    }

    @GetMapping("/activar-acceso")
    public String activacion(@RequestParam(required = false) String token, Model modelo, RedirectAttributes redireccion) {
        if (token != null) { return abrirInvitacion(token, redireccion); }
        modelo.addAttribute("vistaActiva", "activar");
        modelo.addAttribute("usuarioActual", null);
        Object pendiente = modelo.asMap().remove("tokenActivacionPendiente");
        if (!(pendiente instanceof String recibido)) { return "index"; }
        try {
            var invitacion = invitaciones.consultar(recibido);
            modelo.addAttribute("correoInvitado", invitacion.getCorreo());
            modelo.addAttribute("tokenActivacion", recibido);
        } catch (ExcepcionOperacion excepcion) {
            modelo.addAttribute("invitacionInvalida", excepcion.getMessage());
        }
        return "index";
    }

    @PostMapping("/activar-acceso/enlace")
    public String abrirInvitacion(@RequestParam String token, RedirectAttributes redireccion) {
        if (TokensAcceso.formatoValido(token)) {
            redireccion.addFlashAttribute("tokenActivacionPendiente", token);
        } else {
            redireccion.addFlashAttribute("invitacionInvalida", "Revisa el enlace de invitación o solicita uno nuevo.");
        }
        return "redirect:/activar-acceso";
    }

    @PostMapping("/activar-acceso")
    public String activar(@RequestParam(defaultValue = "") String token,
                          @RequestParam(defaultValue = "") String dni,
                          @RequestParam(defaultValue = "") String contrasena,
                          @RequestParam(defaultValue = "") String confirmacion,
                          HttpServletRequest solicitud, RedirectAttributes redireccion) {
        try {
            limite.comprobar(solicitud.getRemoteAddr());
            invitaciones.activar(token, dni, contrasena, confirmacion);
            redireccion.addFlashAttribute("mensajeExito", "Tu acceso está listo. Inicia sesión con tu correo y contraseña.");
            return "redirect:/?vista=login";
        } catch (ExcepcionOperacion | DataIntegrityViolationException excepcion) {
            String mensaje = excepcion instanceof ExcepcionOperacion operacion ? operacion.getMessage()
                    : "El correo o DNI ya tiene una cuenta.";
            redireccion.addFlashAttribute("mensajeError", mensaje);
            redireccion.addFlashAttribute("dniActivacionPrevio", limitar(dni, 8));
            return abrirInvitacion(token, redireccion);
        }
    }

    @PostMapping("/cuenta/contrasena")
    public String cambiarContrasena(@RequestParam(defaultValue = "") String actual,
                                    @RequestParam(defaultValue = "") String nueva,
                                    @RequestParam(defaultValue = "") String confirmacion,
                                    HttpServletRequest solicitud, HttpServletResponse respuesta,
                                    Authentication identidad, RedirectAttributes redireccion) {
        try {
            limite.comprobar(solicitud.getRemoteAddr());
            perfiles.cambiarContrasena(actual, nueva, confirmacion);
        } catch (ExcepcionOperacion excepcion) {
            redireccion.addFlashAttribute("mensajeError", excepcion.getMessage());
            return "redirect:/?vista=cuenta";
        }
        new SecurityContextLogoutHandler().logout(solicitud, respuesta, identidad);
        redireccion.addFlashAttribute("mensajeExito", "Contraseña actualizada. Inicia sesión de nuevo.");
        return "redirect:/?vista=login";
    }

    @PostMapping("/cuenta/contacto")
    public String actualizarContacto(@RequestParam(defaultValue = "") String telefono, RedirectAttributes redireccion) {
        try {
            perfiles.actualizarTelefono(telefono);
            redireccion.addFlashAttribute("contactoActualizado", true);
        } catch (ExcepcionOperacion excepcion) {
            redireccion.addFlashAttribute("errorTelefono", excepcion.getMessage());
            redireccion.addFlashAttribute("telefonoPrevio", limitar(telefono, 30));
        }
        return "redirect:/?vista=cuenta#contacto";
    }

    private String limitar(String valor, int maximo) {
        return valor == null ? "" : valor.substring(0, Math.min(valor.length(), maximo));
    }
}
