package pe.utp.myhome.cuenta;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.stereotype.Controller;
import org.springframework.validation.BindException;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import pe.utp.myhome.catalogo.RutasCatalogo;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.FormulariosWeb;
import pe.utp.myhome.compartido.Validaciones;
import pe.utp.myhome.seguridad.LimiteAcceso;
import pe.utp.myhome.seguridad.ServicioSesion;

@Controller
public class ControladorCuenta {
    private final ServicioCuenta cuentas;
    private final AuthenticationManager autenticador;
    private final SecurityContextRepository contexto;
    private final ServicioSesion sesiones;
    private final LimiteAcceso limite;

    public ControladorCuenta(ServicioCuenta cuentas, AuthenticationManager autenticador,
                            SecurityContextRepository contexto, ServicioSesion sesiones, LimiteAcceso limite) {
        this.cuentas = cuentas;
        this.autenticador = autenticador;
        this.contexto = contexto;
        this.sesiones = sesiones;
        this.limite = limite;
    }

    @PostMapping("/registro")
    public String registrar(@Valid @ModelAttribute DatosRegistro datos, BindingResult validacion,
                            @RequestParam(required = false) String regreso, HttpServletRequest solicitud,
                            HttpServletResponse respuesta, RedirectAttributes redireccion) throws BindException {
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
            return devolverRegistro(datos, regreso, redireccion, "Revisa los campos indicados.");
        }
        try {
            limite.comprobar("registro:" + solicitud.getRemoteAddr());
            cuentas.registrar(datos);
        } catch (ExcepcionOperacion excepcion) {
            if (!pagina) { throw excepcion; }
            return devolverRegistro(datos, regreso, redireccion, excepcion.getMessage());
        } catch (DataIntegrityViolationException excepcion) {
            if (!pagina) { throw excepcion; }
            return devolverRegistro(datos, regreso, redireccion, "El correo o DNI ya se encuentra registrado.");
        }
        autenticar(datos.correo(), datos.contrasena(), solicitud, respuesta);
        return destino(regreso);
    }

    @PostMapping("/login")
    public String ingresar(@RequestParam String correo, @RequestParam("password") String contrasena,
                           @RequestParam(required = false) String regreso, HttpServletRequest solicitud,
                           HttpServletResponse respuesta, RedirectAttributes redireccion) {
        boolean pagina = FormulariosWeb.solicitaPagina(solicitud);
        try {
            limite.comprobar(solicitud.getRemoteAddr());
            Validaciones.contrasena(contrasena);
            autenticar(correo, contrasena, solicitud, respuesta);
            return destino(regreso);
        } catch (AuthenticationException excepcion) {
            return devolverAcceso(pagina ? correo : null, regreso, redireccion, "Credenciales incorrectas.");
        } catch (ExcepcionOperacion excepcion) {
            if (!pagina) { throw excepcion; }
            return devolverAcceso(correo, regreso, redireccion, excepcion.getMessage());
        }
    }

    @GetMapping("/sesion/csrf")
    @ResponseBody
    public Map<String, String> token(CsrfToken token) {
        return Map.of("token", token.getToken(), "parametro", token.getParameterName(), "cabecera", token.getHeaderName());
    }

    @RequestMapping(value = "/logout", method = {RequestMethod.GET, RequestMethod.POST})
    public String salir(HttpServletRequest solicitud, HttpServletResponse respuesta, Authentication identidad) {
        new SecurityContextLogoutHandler().logout(solicitud, respuesta, identidad);
        return "redirect:/?vista=inicio";
    }

    private void autenticar(String correo, String contrasena, HttpServletRequest solicitud,
                            HttpServletResponse respuesta) {
        Authentication identidad = autenticador.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(Validaciones.correo(correo), contrasena));
        new ChangeSessionIdAuthenticationStrategy().onAuthentication(identidad, solicitud, respuesta);
        var nuevoContexto = SecurityContextHolder.createEmptyContext();
        nuevoContexto.setAuthentication(identidad);
        SecurityContextHolder.setContext(nuevoContexto);
        solicitud.getSession().removeAttribute("usuarioActual");
        solicitud.getSession().removeAttribute("idsCitasSesion");
        contexto.saveContext(nuevoContexto, solicitud, respuesta);
    }

    private String devolverRegistro(DatosRegistro datos, String regreso, RedirectAttributes redireccion, String mensaje) {
        if (datos != null) {
            redireccion.addFlashAttribute("registroPrevio", Map.of(
                    "nombreCompleto", Objects.toString(datos.nombreCompleto(), ""),
                    "correo", Objects.toString(datos.correo(), ""),
                    "dni", Objects.toString(datos.dni(), ""),
                    "rol", Objects.toString(datos.rol(), "")));
        }
        redireccion.addFlashAttribute("mensajeError", mensaje);
        conservarRegreso(regreso, redireccion);
        return "redirect:/?vista=registro";
    }

    private String devolverAcceso(String correo, String regreso, RedirectAttributes redireccion, String mensaje) {
        redireccion.addAttribute("err", mensaje);
        conservarRegreso(regreso, redireccion);
        if (correo != null && correo.length() <= 120) {
            redireccion.addFlashAttribute("correoPrevio", correo);
        }
        return "redirect:/?vista=login";
    }

    private void conservarRegreso(String regreso, RedirectAttributes redireccion) {
        String seguro = RutasCatalogo.validarRegreso(regreso);
        if (seguro != null) { redireccion.addAttribute("regreso", seguro); }
    }

    private String destino(String regreso) {
        String seguro = RutasCatalogo.validarRegreso(regreso);
        if (seguro != null) { return "redirect:" + seguro; }
        String rol = sesiones.exigirUsuario().getRol();
        return "redirect:/?vista=" + ("ADMIN".equals(rol) ? "admin" : "PROPIETARIO".equals(rol) ? "publicar" : "buscar");
    }
}
