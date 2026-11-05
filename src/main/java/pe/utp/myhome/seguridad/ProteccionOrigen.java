package pe.utp.myhome.seguridad;

import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.util.Collections;
import java.util.Locale;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Defensa transitoria compatible con los formularios existentes sin alterar las plantillas. */
@Component
public class ProteccionOrigen {
    private static final Set<String> METODOS_SEGUROS = Set.of("GET", "HEAD", "OPTIONS");
    private final URI origenConfigurado;

    public ProteccionOrigen(@Value("${myhome.origen-publico:}") String origenPublico) {
        origenConfigurado = origenPublico.isBlank() ? null : origen(origenPublico, false);
        if (!origenPublico.isBlank() && origenConfigurado == null) {
            throw new IllegalArgumentException("myhome.origen-publico debe contener un origen HTTP o HTTPS válido.");
        }
    }

    public boolean requiereToken(HttpServletRequest solicitud) {
        boolean modifica = !METODOS_SEGUROS.contains(solicitud.getMethod())
                || (solicitud.getContextPath() + "/logout").equals(solicitud.getRequestURI());
        return modifica && !mismoOrigen(solicitud);
    }

    public boolean mismoOrigen(HttpServletRequest solicitud) {
        String contexto = solicitud.getHeader("Sec-Fetch-Site");
        if (contexto != null && !Set.of("same-origin", "none").contains(contexto)) { return false; }
        String cabecera = solicitud.getHeader("Origin");
        URI emisor;
        if (cabecera != null) {
            if (Collections.list(solicitud.getHeaders("Origin")).size() != 1) { return false; }
            emisor = origen(cabecera, false);
        } else {
            emisor = origen(solicitud.getHeader("Referer"), true);
        }
        if (emisor == null) { return false; }
        URI destino = origenConfigurado;
        if (destino == null) {
            try {
                destino = new URI(solicitud.getScheme(), null, solicitud.getServerName(),
                        solicitud.getServerPort(), null, null, null);
            } catch (Exception excepcion) { return false; }
        }
        return emisor.getScheme().equalsIgnoreCase(destino.getScheme())
                && emisor.getHost().equalsIgnoreCase(destino.getHost())
                && puerto(emisor) == puerto(destino);
    }

    private URI origen(String valor, boolean admiteRuta) {
        if (valor == null || valor.isBlank() || "null".equals(valor)) { return null; }
        try {
            URI uri = URI.create(valor);
            if (uri.getScheme() == null || !Set.of("http", "https").contains(uri.getScheme().toLowerCase(Locale.ROOT))
                    || uri.getHost() == null || uri.getRawUserInfo() != null || uri.getFragment() != null
                    || (!admiteRuta && (uri.getRawQuery() != null
                        || (uri.getRawPath() != null && !uri.getRawPath().isEmpty())))) { return null; }
            return uri;
        } catch (IllegalArgumentException excepcion) { return null; }
    }

    private int puerto(URI uri) {
        return uri.getPort() >= 0 ? uri.getPort() : ("https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80);
    }
}
