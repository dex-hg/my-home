package pe.utp.myhome.catalogo;

import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.web.util.UriComponentsBuilder;

public final class RutasCatalogo {
    private static final String BUSCADOR = "/?vista=buscar";
    private static final List<String> FILTROS = List.of("tipoOp", "zona", "presupuestoMax", "habitaciones",
            "perfilFamiliar", "cantidadHijos", "cantidadMascotas", "soloVerificados");
    private static final Set<String> ACCIONES = Set.of("ficha", "visita", "resena");

    private RutasCatalogo() { }

    public static String busqueda(HttpServletRequest solicitud) {
        var ruta = UriComponentsBuilder.fromPath("/").queryParam("vista", "buscar");
        Map<String, String> valores = new LinkedHashMap<>();
        for (String filtro : FILTROS) {
            String valor = solicitud.getParameter(filtro);
            if (valor != null && !valor.isBlank() && valor.length() <= 80) {
                ruta.queryParam(filtro, "{" + filtro + "}");
                valores.put(filtro, valor);
            }
        }
        return ruta.encode().buildAndExpand(valores).toUriString();
    }

    public static String validarRegreso(String valor) {
        if (valor == null || valor.length() > 2400) { return null; }
        try {
            URI ruta = URI.create(valor);
            if (ruta.isAbsolute() || ruta.getRawAuthority() != null || !"/".equals(ruta.getRawPath())
                    || ruta.getRawFragment() != null) {
                return null;
            }
            var parametros = UriComponentsBuilder.fromUri(ruta).build(true).getQueryParams();
            if (!"buscar".equals(parametros.getFirst("vista")) || parametros.entrySet().stream().anyMatch(entrada ->
                    entrada.getValue().size() != 1 || !permitido(entrada.getKey()))) {
                return null;
            }
            String inmueble = parametros.getFirst("inmueble");
            String accion = parametros.getFirst("accion");
            if (parametros.containsKey("inmueble") || parametros.containsKey("accion")) {
                if (inmueble == null || Long.parseLong(inmueble) <= 0 || accion == null || !ACCIONES.contains(accion)) {
                    return null;
                }
            }
            return ruta.toASCIIString();
        } catch (IllegalArgumentException excepcion) {
            return null;
        }
    }

    public static String retomar(String regreso, Long inmueble, String accion) {
        String destino = validarRegreso(regreso);
        var ruta = UriComponentsBuilder.fromUri(URI.create(destino == null ? BUSCADOR : destino))
                .replaceQueryParam("inmueble").replaceQueryParam("accion");
        if (inmueble != null && inmueble > 0 && ACCIONES.contains(accion)) {
            ruta.queryParam("inmueble", inmueble).queryParam("accion", accion);
        }
        return ruta.build(true).toUriString();
    }

    private static boolean permitido(String parametro) {
        return FILTROS.contains(parametro) || Set.of("vista", "inmueble", "accion").contains(parametro);
    }
}
