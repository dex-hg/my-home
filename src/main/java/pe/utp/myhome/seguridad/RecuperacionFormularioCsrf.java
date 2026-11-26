package pe.utp.myhome.seguridad;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.access.AccessDeniedHandlerImpl;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.web.servlet.FlashMap;
import org.springframework.web.servlet.support.SessionFlashMapManager;
import pe.utp.myhome.compartido.FormulariosWeb;

final class RecuperacionFormularioCsrf implements AccessDeniedHandler {
    private static final String CADUCADO = "El formulario caducó. Vuelve a intentarlo.";
    private final AccessDeniedHandler denegacion = new AccessDeniedHandlerImpl();
    private final SessionFlashMapManager avisos = new SessionFlashMapManager();

    private record Destino(String vista, String mensaje, boolean sesionCerrada) { }

    @Override
    public void handle(HttpServletRequest solicitud, HttpServletResponse respuesta, AccessDeniedException excepcion)
            throws IOException, ServletException {
        String origen = solicitud.getHeader("Sec-Fetch-Site");
        String tipo = solicitud.getContentType();
        boolean formulario = tipo != null
                && MediaType.APPLICATION_FORM_URLENCODED_VALUE.equalsIgnoreCase(tipo.split(";", 2)[0].strip());
        if (!(excepcion instanceof CsrfException) || !"POST".equals(solicitud.getMethod())
                || !formulario || !FormulariosWeb.solicitaPagina(solicitud)
                || (origen != null && !"same-origin".equals(origen))) {
            denegacion.handle(solicitud, respuesta, excepcion);
            return;
        }

        String portada = solicitud.getContextPath() + "/";
        String ruta = solicitud.getRequestURI().substring(solicitud.getContextPath().length());
        var identidad = SecurityContextHolder.getContext().getAuthentication();
        boolean autenticado = identidad != null && identidad.isAuthenticated()
                && identidad.getPrincipal() instanceof UsuarioAutenticado;
        Destino destino = recuperar(ruta, autenticado);

        FlashMap aviso = new FlashMap();
        aviso.put(destino.sesionCerrada() ? "mensajeExito" : "mensajeError", destino.mensaje());
        aviso.setTargetRequestPath(portada);
        aviso.addTargetRequestParam("vista", destino.vista());
        avisos.saveOutputFlashMap(aviso, solicitud, respuesta);
        respuesta.setStatus(HttpServletResponse.SC_SEE_OTHER);
        respuesta.setHeader(HttpHeaders.LOCATION, portada + "?vista=" + destino.vista());
    }

    private Destino recuperar(String ruta, boolean autenticado) {
        if ("/logout".equals(ruta)) {
            return autenticado
                    ? new Destino("cuenta", "El formulario caducó. Vuelve a pulsar Cerrar sesión.", false)
                    : new Destino("inicio", "Tu sesión ya terminó.", true);
        }
        if (autenticado) {
            return new Destino("cuenta", CADUCADO, false);
        }
        return switch (ruta) {
            case "/registro" -> new Destino("registro", CADUCADO, false);
            case "/login" -> new Destino("login", CADUCADO, false);
            default -> new Destino("login", "Tu sesión terminó. Inicia sesión para continuar.", false);
        };
    }
}
