package pe.utp.myhome.catalogo;

import java.math.BigDecimal;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.springframework.util.NumberUtils;
import org.springframework.web.util.UriComponentsBuilder;
import org.springframework.web.util.UriUtils;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.inmuebles.TipoVivienda;

public final class RutasCatalogo {
    private static final String BUSCADOR = "/?vista=buscar";
    private static final List<String> FILTROS = List.of("tipoOp", "tipoVivienda", "zona", "presupuestoMax", "habitaciones",
            "perfilFamiliar", "cantidadHijos", "cantidadMascotas", "estacion", "radio");
    private static final Set<String> ACCIONES = Set.of("ficha", "visita", "resena", "chat");
    private static final Set<String> ORDENES = Set.of("precio-asc", "precio-desc");
    private static final Set<String> CLAVES_RUTA = Set.of("vista", "inmueble", "accion", "modo", "orden", "soloVerificados", "alerta");

    public record FiltroActivo(String etiqueta, String enlace) { }

    private RutasCatalogo() { }

    public static String busqueda(FiltrosCatalogo filtros, boolean mapa, String orden) {
        var valores = new LinkedHashMap<String, Object>();
        valores.put("tipoOp", filtros.modalidad());
        valores.put("tipoVivienda", filtros.tipo());
        valores.put("zona", filtros.zona());
        valores.put("presupuestoMax", filtros.presupuesto() == null ? null
                : BigDecimal.valueOf(filtros.presupuesto()).stripTrailingZeros().toPlainString());
        valores.put("habitaciones", filtros.habitaciones());
        valores.put("perfilFamiliar", filtros.perfil());
        valores.put("cantidadHijos", filtros.hijos());
        valores.put("cantidadMascotas", filtros.mascotas());
        valores.put("estacion", filtros.estacion());
        valores.put("radio", filtros.radio());
        var ruta = UriComponentsBuilder.fromPath("/").queryParam("vista", "buscar");
        Map<String, String> parametros = new LinkedHashMap<>();
        valores.forEach((filtro, dato) -> {
            if (dato != null && !dato.toString().isBlank() && esFiltroActivo(filtro, dato.toString())) {
                ruta.queryParam(filtro, "{" + filtro + "}");
                parametros.put(filtro, dato.toString());
            }
        });
        if (ordenValido(orden)) { ruta.queryParam("orden", orden); }
        if (mapa) { ruta.queryParam("modo", "mapa"); }
        return ruta.encode().buildAndExpand(parametros).toUriString();
    }

    public static FiltrosCatalogo leerFiltros(Function<String, String> parametro) {
        try {
            return new FiltrosCatalogo(defecto(parametro.apply("tipoOp"), "TODOS"),
                    TipoVivienda.leer(parametro.apply("tipoVivienda")), defecto(parametro.apply("zona"), "TODAS"),
                    numero(parametro.apply("presupuestoMax"), Double.class), numero(parametro.apply("habitaciones"), Integer.class),
                    defecto(parametro.apply("perfilFamiliar"), "TODOS"), numero(parametro.apply("cantidadHijos"), Integer.class),
                    numero(parametro.apply("cantidadMascotas"), Integer.class), EstacionMetro.leer(parametro.apply("estacion")),
                    numero(parametro.apply("radio"), Integer.class));
        } catch (IllegalArgumentException excepcion) {
            throw ExcepcionOperacion.datosInvalidos("Los filtros deben contener valores válidos.");
        }
    }

    public static FiltrosCatalogo leerFiltros(String regreso) {
        var parametros = UriComponentsBuilder.fromUriString(regreso).build(true).getQueryParams();
        return leerFiltros(filtro -> {
            String valor = parametros.getFirst(filtro);
            return valor == null ? null : UriUtils.decode(valor, StandardCharsets.UTF_8);
        });
    }

    public static String deBusquedaGuardada(String regreso) {
        String segura = validarRegreso(regreso);
        if (segura == null) { throw ExcepcionOperacion.datosInvalidos("La búsqueda no es válida."); }
        var parametros = UriComponentsBuilder.fromUriString(segura).build(true).getQueryParams();
        return busqueda(leerFiltros(segura), "mapa".equals(parametros.getFirst("modo")), parametros.getFirst("orden"));
    }

    public static String editarBusqueda(String ruta, Long identificador) {
        return identificador == null ? ruta : ruta + "&editarBusqueda=" + identificador;
    }

    static String abrirAlerta(String ruta) { return ruta + "&alerta=true"; }

    public static String origenBusqueda(String ruta) {
        String segura = validarRegreso(ruta);
        if (segura == null) { return null; }
        return UriComponentsBuilder.fromUriString(segura).replaceQueryParam("inmueble")
                .replaceQueryParam("accion").replaceQueryParam("alerta").build(true).toUriString();
    }

    public static String conOrigenBusqueda(String destino, String origen) {
        String segura = origenBusqueda(origen);
        return segura == null ? destino : destino + "&regreso=" + UriUtils.encodeQueryParam(segura, StandardCharsets.UTF_8);
    }

    private static <N extends Number> N numero(String valor, Class<N> tipo) {
        return valor == null || valor.isBlank() ? null : NumberUtils.parseNumber(valor, tipo);
    }

    private static String defecto(String valor, String defecto) { return valor == null || valor.isBlank() ? defecto : valor; }

    public static boolean ordenValido(String orden) {
        return orden != null && ORDENES.contains(orden);
    }

    public static String modo(String busqueda, boolean mapa) {
        var ruta = UriComponentsBuilder.fromUri(URI.create(busqueda)).replaceQueryParam("modo");
        if (mapa) { ruta.queryParam("modo", "mapa"); }
        return ruta.build(true).toUriString();
    }

    static Map<String, String> parametrosParaOrdenar(String busqueda) {
        var parametros = new LinkedHashMap<>(UriComponentsBuilder.fromUri(URI.create(busqueda))
                .replaceQueryParam("orden").build(true).getQueryParams().toSingleValueMap());
        parametros.replaceAll((clave, valor) -> UriUtils.decode(valor, StandardCharsets.UTF_8));
        return parametros;
    }

    public static List<FiltroActivo> filtrosActivos(String busqueda) {
        URI uri = URI.create(busqueda);
        var parametros = UriComponentsBuilder.fromUri(uri).build(true).getQueryParams();
        return FILTROS.stream().filter(filtro -> parametros.containsKey(filtro) && !"radio".equals(filtro)).map(filtro -> {
            String valor = UriUtils.decode(parametros.getFirst(filtro), StandardCharsets.UTF_8);
            var enlace = UriComponentsBuilder.fromUri(uri).replaceQueryParam(filtro);
            String etiqueta = etiqueta(filtro, valor);
            if ("estacion".equals(filtro)) {
                enlace.replaceQueryParam("radio");
                etiqueta += " · " + parametros.getFirst("radio") + " m";
            }
            return new FiltroActivo(etiqueta, enlace.build(true).toUriString());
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
            if ((parametros.containsKey("alerta") && !"true".equals(parametros.getFirst("alerta")))
                    || (parametros.containsKey("modo") && !"mapa".equals(parametros.getFirst("modo")))
                    || (parametros.containsKey("orden") && !ordenValido(parametros.getFirst("orden")))) {
                return null;
            }
            if (parametros.containsKey("tipoVivienda")) {
                String clase = parametros.getFirst("tipoVivienda");
                if (clase == null) { return null; }
                TipoVivienda.valueOf(clase);
            }
            if (parametros.containsKey("estacion")) {
                String estacion = parametros.getFirst("estacion");
                if (estacion == null) { return null; }
                EstacionMetro.valueOf(estacion);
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
                .replaceQueryParam("inmueble").replaceQueryParam("accion").replaceQueryParam("alerta");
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
            case "estacion" -> EstacionMetro.valueOf(valor).getNombre();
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
