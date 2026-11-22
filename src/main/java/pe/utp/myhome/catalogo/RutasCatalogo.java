package pe.utp.myhome.catalogo;

import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.util.NumberUtils;
import org.springframework.web.util.UriComponentsBuilder;
import org.springframework.web.util.UriUtils;
import pe.utp.myhome.inmuebles.TipoVivienda;

public final class RutasCatalogo {
    private static final String BUSCADOR = "/?vista=buscar";
    private static final List<String> FILTROS = List.of("tipoOp", "tipoVivienda", "zona", "presupuestoMax", "habitaciones",
            "perfilFamiliar", "cantidadHijos", "cantidadMascotas");
    private static final Set<String> ACCIONES = Set.of("ficha", "visita", "resena", "chat");
    private static final Set<String> ORDENES = Set.of("precio-asc", "precio-desc");
    private static final Set<String> CLAVES_RUTA = Set.of("vista", "inmueble", "accion", "modo", "orden", "soloVerificados");

    public record FiltroActivo(String etiqueta, String enlace) { }

    private RutasCatalogo() { }

    public static String busqueda(HttpServletRequest solicitud, boolean mapa, String orden) {
        var ruta = UriComponentsBuilder.fromPath("/").queryParam("vista", "buscar");
        Map<String, String> valores = new LinkedHashMap<>();
        for (String filtro : FILTROS) {
            String valor = solicitud.getParameter(filtro);
            if (valor != null && !valor.isBlank() && valor.length() <= 80 && esFiltroActivo(filtro, valor)) {
                ruta.queryParam(filtro, "{" + filtro + "}");
                valores.put(filtro, valor);
            }
        }
        if (ordenValido(orden)) { ruta.queryParam("orden", orden); }
        if (mapa) { ruta.queryParam("modo", "mapa"); }
        return ruta.encode().buildAndExpand(valores).toUriString();
    }

    public static boolean ordenValido(String orden) {
        return orden != null && ORDENES.contains(orden);
    }

    public static String modo(String busqueda, boolean mapa) {
        var ruta = UriComponentsBuilder.fromUri(URI.create(busqueda)).replaceQueryParam("modo");
        if (mapa) { ruta.queryParam("modo", "mapa"); }
        return ruta.build(true).toUriString();
    }

    public static List<FiltroActivo> filtrosActivos(String busqueda) {
        URI uri = URI.create(busqueda);
        var parametros = UriComponentsBuilder.fromUri(uri).build(true).getQueryParams();
        return FILTROS.stream().filter(parametros::containsKey).map(filtro -> {
            String valor = UriUtils.decode(parametros.getFirst(filtro), StandardCharsets.UTF_8);
            String enlace = UriComponentsBuilder.fromUri(uri).replaceQueryParam(filtro).build(true).toUriString();
            return new FiltroActivo(etiqueta(filtro, valor), enlace);
        }).toList();
    }

    public static String sinFiltros(String busqueda) {
        var ruta = UriComponentsBuilder.fromUri(URI.create(busqueda));
        FILTROS.forEach(ruta::replaceQueryParam);
        return ruta.build(true).toUriString();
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
            if ((parametros.containsKey("modo") && !"mapa".equals(parametros.getFirst("modo")))
                    || (parametros.containsKey("orden") && !ordenValido(parametros.getFirst("orden")))) {
                return null;
            }
            if (parametros.containsKey("tipoVivienda")) {
                String clase = parametros.getFirst("tipoVivienda");
                if (clase == null) { return null; }
                TipoVivienda.valueOf(clase);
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
        return FILTROS.contains(parametro) || CLAVES_RUTA.contains(parametro);
    }

    private static boolean esFiltroActivo(String filtro, String valor) {
        return switch (filtro) {
            case "tipoOp", "perfilFamiliar" -> !"TODOS".equalsIgnoreCase(valor);
            case "zona" -> !"TODAS".equalsIgnoreCase(valor);
            case "presupuestoMax" -> NumberUtils.parseNumber(valor, Double.class) > 0;
            case "habitaciones" -> NumberUtils.parseNumber(valor, Integer.class) > 0;
            default -> true;
        };
    }

    private static String etiqueta(String filtro, String valor) {
        return switch (filtro) {
            case "tipoVivienda" -> TipoVivienda.valueOf(valor).getEtiqueta();
            case "presupuestoMax" -> "Hasta S/ " + BigDecimal.valueOf(NumberUtils.parseNumber(valor, Double.class))
                    .stripTrailingZeros().toPlainString();
            case "habitaciones" -> {
                int habitaciones = NumberUtils.parseNumber(valor, Integer.class);
                yield "Habitaciones: " + habitaciones + (habitaciones >= 3 ? "+" : "");
            }
            case "cantidadHijos" -> "Hijos: " + valor;
            case "cantidadMascotas" -> "Mascotas: " + valor;
            default -> valor;
        };
    }
}
