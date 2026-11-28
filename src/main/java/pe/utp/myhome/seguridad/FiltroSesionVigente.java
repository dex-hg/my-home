package pe.utp.myhome.seguridad;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.web.filter.OncePerRequestFilter;

class FiltroSesionVigente extends OncePerRequestFilter {
    private final ServicioSesion sesiones;
    private final SecurityContextLogoutHandler cierre = new SecurityContextLogoutHandler();

    FiltroSesionVigente(ServicioSesion sesiones) { this.sesiones = sesiones; }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest solicitud) {
        String ruta = solicitud.getServletPath();
        return ruta.startsWith("/css/") || ruta.startsWith("/js/") || ruta.startsWith("/images/")
                || ruta.startsWith("/webjars/") || "/favicon.ico".equals(ruta) || "/datos/limite-sjl.geojson".equals(ruta);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest solicitud, HttpServletResponse respuesta, FilterChain siguiente)
            throws ServletException, IOException {
        if (sesiones.prepararSolicitud(solicitud)) {
            cierre.logout(solicitud, respuesta, SecurityContextHolder.getContext().getAuthentication());
        }
        siguiente.doFilter(solicitud, respuesta);
    }
}
