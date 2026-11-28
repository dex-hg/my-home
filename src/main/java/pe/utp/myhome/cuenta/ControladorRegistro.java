package pe.utp.myhome.cuenta;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindException;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.util.WebUtils;
import pe.utp.myhome.catalogo.RutasCatalogo;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.FormulariosWeb;
import pe.utp.myhome.compartido.Validaciones;
import pe.utp.myhome.cuenta.ServicioRegistroCorreo.Pendiente;
import pe.utp.myhome.cuenta.ServicioVerificacionesCorreo.CodigoInvalido;
import pe.utp.myhome.cuenta.ServicioVerificacionesCorreo.Emision;
import pe.utp.myhome.seguridad.LimiteAcceso;
import pe.utp.myhome.seguridad.UsuarioAutenticado;

@Controller
class ControladorRegistro {
    static final String REGISTRO_PENDIENTE = "verificacionRegistro";
    private static final String PANTALLA = "redirect:/registro/codigo";
    private static final String REGISTRO = "redirect:/?vista=registro";
    private static final String DATOS_OCUPADOS = "El correo o DNI ya se encuentra registrado.";
    private final ServicioRegistroCorreo registro;
    private final ServicioInvitaciones invitaciones;
    private final EntregaCodigoCorreo correo;
    private final LimiteAcceso limite;
    private final AccesoWeb acceso;

    ControladorRegistro(ServicioRegistroCorreo registro, ServicioInvitaciones invitaciones,
                        EntregaCodigoCorreo correo, LimiteAcceso limite, AccesoWeb acceso) {
        this.registro = registro;
        this.invitaciones = invitaciones;
        this.correo = correo;
        this.limite = limite;
        this.acceso = acceso;
    }

    @PostMapping("/registro")
    String registrar(@Valid @ModelAttribute DatosRegistro datos, BindingResult validacion,
                     @RequestParam(required = false) String regreso, HttpServletRequest solicitud,
                     RedirectAttributes redireccion) throws BindException {
        boolean pagina = FormulariosWeb.solicitaPagina(solicitud);
        if (pagina && datos != null && !validacion.hasFieldErrors("contrasena")) {
            try {
                Validaciones.contrasena(datos.contrasena());
            } catch (ExcepcionOperacion excepcion) {
                validacion.rejectValue("contrasena", "contrasena.invalida", excepcion.getMessage());
            }
        }
        if (validacion.hasErrors()) {
            if (!pagina) { throw new BindException(validacion); }
            Map<String, String> errores = new LinkedHashMap<>();
            validacion.getFieldErrors().forEach(error -> errores.putIfAbsent(error.getField(),
                    Objects.toString(error.getDefaultMessage(), "Revisa este campo.")));
            redireccion.addFlashAttribute("erroresRegistro", errores);
            redireccion.addFlashAttribute("mensajeError", "Revisa los campos indicados.");
            return regresarAlRegistro(datos.correo(), datos.dni(), datos.rol(), regreso, redireccion);
        }
        try {
            limite.comprobar("registro:" + solicitud.getRemoteAddr());
            return comenzar(registro.preparar(datos, RutasCatalogo.validarRegreso(regreso)), solicitud, redireccion);
        } catch (ExcepcionOperacion excepcion) {
            if (!pagina) { throw excepcion; }
            redireccion.addFlashAttribute("mensajeError", excepcion.getMessage());
            return regresarAlRegistro(datos.correo(), datos.dni(), datos.rol(), regreso, redireccion);
        }
    }

    @GetMapping("/activar-acceso")
    String activacion(@RequestParam(required = false) String token, Model modelo, RedirectAttributes redireccion) {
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
    String abrirInvitacion(@RequestParam String token, RedirectAttributes redireccion) {
        if (TokensAcceso.formatoValido(token)) {
            redireccion.addFlashAttribute("tokenActivacionPendiente", token);
        } else {
            redireccion.addFlashAttribute("invitacionInvalida", "Revisa el enlace de invitación o solicita uno nuevo.");
        }
        return "redirect:/activar-acceso";
    }

    @PostMapping("/activar-acceso")
    String activar(@RequestParam(defaultValue = "") String token, @RequestParam(defaultValue = "") String dni,
                   @RequestParam(defaultValue = "") String contrasena, @RequestParam(defaultValue = "") String confirmacion,
                   HttpServletRequest solicitud, RedirectAttributes redireccion) {
        try {
            limite.comprobar("registro:" + solicitud.getRemoteAddr());
            return comenzar(registro.prepararInvitacion(token, dni, contrasena, confirmacion), solicitud, redireccion);
        } catch (ExcepcionOperacion excepcion) {
            redireccion.addFlashAttribute("mensajeError", excepcion.getMessage());
            redireccion.addFlashAttribute("dniActivacionPrevio", dni.substring(0, Math.min(dni.length(), 8)));
            return abrirInvitacion(token, redireccion);
        }
    }

    @GetMapping("/registro/codigo")
    String mostrar(HttpServletRequest solicitud, Model modelo, RedirectAttributes redireccion) {
        var sesion = solicitud.getSession(false);
        if (sesion == null) { return REGISTRO; }
        synchronized (WebUtils.getSessionMutex(sesion)) {
            var pendiente = pendiente(sesion);
            if (pendiente == null) { return REGISTRO; }
            if (!registro.vigente(pendiente)) {
                redireccion.addFlashAttribute("mensajeError", "La verificación caducó. Vuelve a iniciar el registro.");
                return regresar(sesion, pendiente, redireccion);
            }
            modelo.addAttribute("vistaActiva", "codigo-registro");
            modelo.addAttribute("tituloPagina", "Confirma tu correo");
            modelo.addAttribute("destinoRegistro", pendiente.correo());
            return "index";
        }
    }

    @PostMapping("/registro/codigo")
    String confirmar(@RequestParam(defaultValue = "") String codigo, HttpServletRequest solicitud,
                     HttpServletResponse respuesta, RedirectAttributes redireccion) {
        var sesion = solicitud.getSession(false);
        if (sesion == null) { return REGISTRO; }
        synchronized (WebUtils.getSessionMutex(sesion)) {
            var pendiente = pendiente(sesion);
            if (pendiente == null) { return REGISTRO; }
            Usuario usuario;
            try {
                limite.comprobar("registro-confirmacion:" + solicitud.getRemoteAddr());
                usuario = registro.confirmar(pendiente, codigo);
            } catch (CodigoInvalido excepcion) {
                redireccion.addFlashAttribute("mensajeError", excepcion.getMessage());
                return excepcion.terminado() ? regresar(sesion, pendiente, redireccion) : PANTALLA;
            } catch (ExcepcionOperacion excepcion) {
                boolean reintentable = excepcion.getEstado().is5xxServerError() || excepcion.getEstado() == HttpStatus.TOO_MANY_REQUESTS;
                if (!FormulariosWeb.solicitaPagina(solicitud)) {
                    if (!reintentable) { sesion.removeAttribute(REGISTRO_PENDIENTE); }
                    throw excepcion;
                }
                redireccion.addFlashAttribute("mensajeError", excepcion.getMessage());
                return reintentable ? PANTALLA : regresar(sesion, pendiente, redireccion);
            } catch (DataIntegrityViolationException excepcion) {
                if (!FormulariosWeb.solicitaPagina(solicitud)) {
                    sesion.removeAttribute(REGISTRO_PENDIENTE);
                    throw ExcepcionOperacion.conflicto(DATOS_OCUPADOS);
                }
                redireccion.addFlashAttribute("mensajeError", DATOS_OCUPADOS);
                return regresar(sesion, pendiente, redireccion);
            }
            sesion.removeAttribute(REGISTRO_PENDIENTE);
            if (pendiente.esInvitacion()) {
                redireccion.addFlashAttribute("mensajeExito", "Tu acceso está listo. Inicia sesión con tu correo y contraseña.");
                return "redirect:/?vista=login";
            }
            var principal = new UsuarioAutenticado(usuario);
            principal.eraseCredentials();
            acceso.abrir(UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities()), solicitud, respuesta);
            return "redirect:" + (pendiente.regreso() == null ? "/?vista=panel" : pendiente.regreso());
        }
    }

    @PostMapping("/registro/codigo/reenviar")
    String reenviar(HttpServletRequest solicitud, RedirectAttributes redireccion) {
        var sesion = solicitud.getSession(false);
        if (sesion == null) { return REGISTRO; }
        Emision emision;
        synchronized (WebUtils.getSessionMutex(sesion)) {
            var pendiente = pendiente(sesion);
            if (pendiente == null) { return REGISTRO; }
            try {
                limite.comprobar("registro:" + solicitud.getRemoteAddr());
                emision = registro.emitir(pendiente);
            } catch (ExcepcionOperacion excepcion) {
                redireccion.addFlashAttribute("mensajeError", excepcion.getMessage());
                return excepcion instanceof CodigoInvalido invalido && invalido.terminado()
                        ? regresar(sesion, pendiente, redireccion) : PANTALLA;
            }
        }
        return enviar(emision, redireccion);
    }

    @PostMapping("/registro/codigo/volver")
    String volver(HttpServletRequest solicitud, RedirectAttributes redireccion) {
        var sesion = solicitud.getSession(false);
        if (sesion == null) { return REGISTRO; }
        synchronized (WebUtils.getSessionMutex(sesion)) {
            var pendiente = pendiente(sesion);
            return pendiente == null ? REGISTRO : regresar(sesion, pendiente, redireccion);
        }
    }

    private String comenzar(Pendiente pendiente, HttpServletRequest solicitud, RedirectAttributes redireccion) {
        var sesion = solicitud.getSession();
        Emision emision;
        synchronized (WebUtils.getSessionMutex(sesion)) {
            emision = registro.emitir(pendiente);
            sesion.setAttribute(REGISTRO_PENDIENTE, pendiente);
        }
        return enviar(emision, redireccion);
    }

    private String enviar(Emision emision, RedirectAttributes redireccion) {
        if (correo.entregar(emision)) {
            redireccion.addFlashAttribute("mensajeExito", "Enviamos un código a tu correo.");
        } else {
            redireccion.addFlashAttribute("mensajeError", EntregaCodigoCorreo.ERROR_ENVIO);
        }
        return PANTALLA;
    }

    private Pendiente pendiente(HttpSession sesion) { return (Pendiente) sesion.getAttribute(REGISTRO_PENDIENTE); }

    private String regresar(HttpSession sesion, Pendiente pendiente, RedirectAttributes redireccion) {
        sesion.removeAttribute(REGISTRO_PENDIENTE);
        if (pendiente.esInvitacion()) {
            redireccion.addFlashAttribute("dniActivacionPrevio", pendiente.dni());
            return abrirInvitacion(pendiente.tokenInvitacion(), redireccion);
        }
        return regresarAlRegistro(pendiente.correo(), pendiente.dni(), pendiente.rol(), pendiente.regreso(), redireccion);
    }

    private String regresarAlRegistro(String correo, String dni, String rol, String regreso, RedirectAttributes redireccion) {
        redireccion.addFlashAttribute("registroPrevio", Map.of("correo", Objects.toString(correo, ""),
                "dni", Objects.toString(dni, ""), "rol", Objects.toString(rol, "")));
        String seguro = RutasCatalogo.validarRegreso(regreso);
        if (seguro != null) { redireccion.addAttribute("regreso", seguro); }
        return REGISTRO;
    }
}
