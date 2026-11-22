package pe.utp.myhome.cuenta;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Component;

@Component
class AccesoWeb {
    static final String CONFIRMACION_ADMIN = "verificacionInvitacion";
    private final SecurityContextRepository contexto;

    AccesoWeb(SecurityContextRepository contexto) { this.contexto = contexto; }

    void abrir(Authentication identidad, HttpServletRequest solicitud, HttpServletResponse respuesta) {
        new ChangeSessionIdAuthenticationStrategy().onAuthentication(identidad, solicitud, respuesta);
        var nuevoContexto = SecurityContextHolder.createEmptyContext();
        nuevoContexto.setAuthentication(identidad);
        SecurityContextHolder.setContext(nuevoContexto);
        var sesion = solicitud.getSession();
        sesion.removeAttribute("usuarioActual");
        sesion.removeAttribute("idsCitasSesion");
        sesion.removeAttribute(ControladorIngresoCorreo.INGRESO);
        sesion.removeAttribute(ControladorSeguridadCorreo.OPERACION);
        sesion.removeAttribute(CONFIRMACION_ADMIN);
        sesion.removeAttribute(ControladorRestablecimiento.PERMISO);
        contexto.saveContext(nuevoContexto, solicitud, respuesta);
    }
}
