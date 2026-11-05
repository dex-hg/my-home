package pe.utp.myhome.cuenta;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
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
import org.springframework.web.bind.annotation.*;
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
    public String registrar(@Valid @ModelAttribute DatosRegistro datos, HttpServletRequest solicitud,
                            HttpServletResponse respuesta) {
        cuentas.registrar(datos);
        autenticar(datos.correo(), datos.contrasena(), solicitud, respuesta);
        return destino();
    }

    @PostMapping("/login")
    public String ingresar(@RequestParam String correo, @RequestParam("password") String contrasena,
                           HttpServletRequest solicitud, HttpServletResponse respuesta) {
        limite.comprobar(solicitud.getRemoteAddr());
        try {
            Validaciones.contrasena(contrasena);
            autenticar(correo, contrasena, solicitud, respuesta);
            return destino();
        } catch (AuthenticationException excepcion) {
            return "redirect:/?vista=login&err=" + URLEncoder.encode("Credenciales incorrectas.", StandardCharsets.UTF_8);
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

    private String destino() {
        String rol = sesiones.exigirUsuario().getRol();
        return "redirect:/?vista=" + ("ADMIN".equals(rol) ? "admin" : "PROPIETARIO".equals(rol) ? "publicar" : "buscar");
    }
}
