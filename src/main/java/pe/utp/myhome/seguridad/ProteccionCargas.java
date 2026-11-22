package pe.utp.myhome.seguridad;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Set;
import java.util.concurrent.Semaphore;
import java.util.function.Supplier;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRequestHandler;
import org.springframework.security.web.csrf.XorCsrfTokenRequestAttributeHandler;
import org.springframework.web.filter.OncePerRequestFilter;

final class ProteccionCargas extends OncePerRequestFilter implements CsrfTokenRequestHandler {
    static final String RUTA_CONTRATO = "/alquileres/contratos";
    static final Set<String> RUTAS_ANUNCIOS = Set.of("/publicar", "/inmuebles/reenviar", "/inmuebles/archivos");
    private final XorCsrfTokenRequestAttributeHandler tokens = new XorCsrfTokenRequestAttributeHandler();
    private final Semaphore cupos = new Semaphore(2);
    private final ServicioSesion sesiones;

    ProteccionCargas(ServicioSesion sesiones) { this.sesiones = sesiones; }

    @Override
    public void handle(HttpServletRequest solicitud, HttpServletResponse respuesta, Supplier<CsrfToken> token) {
        tokens.handle(solicitud, respuesta, token);
    }

    @Override
    public String resolveCsrfTokenValue(HttpServletRequest solicitud, CsrfToken token) {
        // Buscar el token en el cuerpo multipart obligaría a leerlo antes de la autorización.
        if (multipart(solicitud) && solicitud.getHeader(token.getHeaderName()) == null) { return null; }
        return tokens.resolveCsrfTokenValue(solicitud, token);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest solicitud, HttpServletResponse respuesta, FilterChain cadena)
            throws ServletException, IOException {
        if (!multipart(solicitud)) {
            cadena.doFilter(solicitud, respuesta);
            return;
        }
        String ruta = solicitud.getRequestURI().substring(solicitud.getContextPath().length());
        boolean contrato = RUTA_CONTRATO.equals(ruta);
        if (!"POST".equals(solicitud.getMethod()) || (!contrato && !RUTAS_ANUNCIOS.contains(ruta))) {
            respuesta.sendError(415);
            return;
        }
        var usuario = sesiones.actual();
        if (usuario == null || (!contrato && !"PROPIETARIO".equals(usuario.getRol()))) {
            respuesta.sendError(403);
            return;
        }
        if (!cupos.tryAcquire()) {
            respuesta.setHeader("Retry-After", "3");
            respuesta.sendError(429);
            return;
        }
        try { cadena.doFilter(solicitud, respuesta); }
        finally { cupos.release(); }
    }

    private boolean multipart(HttpServletRequest solicitud) {
        String tipo = solicitud.getContentType();
        return tipo != null && tipo.regionMatches(true, 0, "multipart/", 0, "multipart/".length());
    }
}
