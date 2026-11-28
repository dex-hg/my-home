package pe.utp.myhome.cuenta;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Map;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import pe.utp.myhome.catalogo.RutasCatalogo;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.FormulariosWeb;
import pe.utp.myhome.compartido.Validaciones;
import pe.utp.myhome.seguridad.LimiteAcceso;
import pe.utp.myhome.seguridad.ServicioSesion;
import static pe.utp.myhome.cuenta.ControladorIngresoCorreo.*;
import static pe.utp.myhome.cuenta.EntregaCodigoCorreo.ERROR_ENVIO;

@Controller
public class ControladorCuenta {
    private final AuthenticationManager autenticador;
    private final AccesoWeb acceso;
    private final ServicioIngresoCorreo ingreso;
    private final EntregaCodigoCorreo correoTransaccional;
    private final ServicioSesion sesiones;
    private final LimiteAcceso limite;

    public ControladorCuenta(AuthenticationManager autenticador,
                            AccesoWeb acceso, ServicioSesion sesiones, LimiteAcceso limite,
                            ServicioIngresoCorreo ingreso, EntregaCodigoCorreo correoTransaccional) {
        this.autenticador = autenticador;
        this.acceso = acceso;
        this.sesiones = sesiones;
        this.limite = limite;
        this.ingreso = ingreso;
        this.correoTransaccional = correoTransaccional;
    }

    @PostMapping("/login")
    public String ingresar(@RequestParam String correo, @RequestParam("password") String contrasena,
                           @RequestParam(required = false) String regreso, @RequestParam(required = false) Long aviso,
                           HttpServletRequest solicitud,
                           HttpServletResponse respuesta, RedirectAttributes redireccion) {
        boolean pagina = FormulariosWeb.solicitaPagina(solicitud);
        try {
            limite.comprobar("ingreso-ip:" + solicitud.getRemoteAddr());
            String normalizado = Validaciones.correo(correo);
            limite.comprobar("ingreso-cuenta:" + normalizado);
            Validaciones.contrasena(contrasena);
            var identidad = autenticar(normalizado, contrasena);
            return continuar(identidad, regreso, aviso, solicitud, respuesta, redireccion);
        } catch (AuthenticationException excepcion) {
            return devolverAcceso(pagina ? correo : null, regreso, aviso, redireccion, pagina ? "Credenciales incorrectas." : null);
        } catch (ServicioIngresoCorreo.AccesoVetado excepcion) {
            if (!pagina) { throw excepcion; }
            return devolverAcceso(correo, regreso, aviso, redireccion, excepcion.getMessage());
        } catch (ExcepcionOperacion excepcion) {
            if (!pagina) { throw excepcion; }
            return devolverAcceso(correo, regreso, aviso, redireccion, excepcion.getMessage());
        }
    }

    @GetMapping("/sesion/csrf")
    @ResponseBody
    public Map<String, String> token(CsrfToken token) {
        return Map.of("token", token.getToken(), "parametro", token.getParameterName(), "cabecera", token.getHeaderName());
    }

    @PostMapping("/logout")
    public String salir(HttpServletRequest solicitud, HttpServletResponse respuesta, Authentication identidad) {
        new SecurityContextLogoutHandler().logout(solicitud, respuesta, identidad);
        return "redirect:/?vista=inicio";
    }

    private Authentication autenticar(String correoNormalizado, String contrasena) {
        return autenticador.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(correoNormalizado, contrasena));
    }

    private String continuar(Authentication identidad, String regreso, Long aviso, HttpServletRequest solicitud,
                             HttpServletResponse respuesta, RedirectAttributes redireccion) {
        String destino = aviso != null && aviso > 0 ? "/notificaciones/enlace?id=" + aviso : RutasCatalogo.validarRegreso(regreso);
        var anterior = pendiente(solicitud);
        var inicio = ingreso.iniciar(identidad, anterior == null ? null : anterior.id());
        if (!inicio.requiereCodigo()) {
            acceso.abrir(identidad, solicitud, respuesta);
            return "redirect:" + (destino == null ? sesiones.destinoInicial() : destino);
        }
        var emision = inicio.emision();
        if (emision == null) { return PANTALLA; }
        new SecurityContextLogoutHandler().logout(solicitud, respuesta, identidad);
        solicitud.getSession().setAttribute(INGRESO, new Pendiente(emision.id(), destino));
        if (!correoTransaccional.entregar(emision)) { redireccion.addFlashAttribute("mensajeError", ERROR_ENVIO); }
        return PANTALLA;
    }

    private String devolverAcceso(String correo, String regreso, Long aviso, RedirectAttributes redireccion, String mensaje) {
        if (mensaje != null) { redireccion.addFlashAttribute("mensajeError", mensaje); }
        conservarRegreso(regreso, redireccion);
        if (aviso != null && aviso > 0) { redireccion.addAttribute("aviso", aviso); }
        if (correo != null && correo.length() <= 120) {
            redireccion.addFlashAttribute("correoPrevio", correo);
        }
        return "redirect:/?vista=login";
    }

    private void conservarRegreso(String regreso, RedirectAttributes redireccion) {
        String seguro = RutasCatalogo.validarRegreso(regreso);
        if (seguro != null) { redireccion.addAttribute("regreso", seguro); }
    }

}
