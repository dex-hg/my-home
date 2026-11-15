package pe.utp.myhome.ubicaciones;

import com.fasterxml.jackson.annotation.JsonIgnore;
import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.Validaciones;
import tools.jackson.databind.JsonNode;

@Service
public class BuscadorDirecciones {
    public record ResultadoDireccion(String etiqueta, double latitud, double longitud,
                                     @JsonIgnore String calle, @JsonIgnore String numero) { }
    private record EntradaCache(Instant vence, List<ResultadoDireccion> resultados) { }
    private final RestClient cliente;
    private final String proveedor;
    private final TerritorioSjl territorio;
    private final Clock reloj;
    private final Map<String, EntradaCache> cache = new LinkedHashMap<>();
    private Instant siguienteConsulta = Instant.MIN;

    @Autowired
    public BuscadorDirecciones(TerritorioSjl territorio,
                              @Value("${myhome.mapas.geocodificador-url:https://photon.komoot.io}") String proveedor) {
        this(territorio, proveedor, crearCliente(), Clock.systemUTC());
    }

    public BuscadorDirecciones(TerritorioSjl territorio, String proveedor, RestClient cliente, Clock reloj) {
        this.territorio = territorio;
        this.proveedor = proveedor.replaceAll("/+$", "");
        this.cliente = cliente;
        this.reloj = reloj;
    }

    public List<ResultadoDireccion> buscar(String direccion) {
        String consulta = Validaciones.texto(direccion, 3, 160, "dirección o referencia").replaceAll("(?U)\\s+", " ");
        String clave = consulta.toLowerCase(Locale.ROOT);
        Instant ahora = reloj.instant();
        synchronized (cache) {
            cache.entrySet().removeIf(entrada -> !entrada.getValue().vence().isAfter(ahora));
            EntradaCache guardada = cache.get(clave);
            if (guardada != null) { return guardada.resultados(); }
            if (ahora.isBefore(siguienteConsulta)) {
                throw new ExcepcionOperacion(HttpStatus.TOO_MANY_REQUESTS, "Espera un momento antes de buscar otra dirección.");
            }
            siguienteConsulta = ahora.plusMillis(1100);
        }
        JsonNode respuesta;
        try {
            respuesta = cliente.get().uri(proveedor + "/api/?q={consulta}&limit=10&lat=-11.98&lon=-76.98"
                            + "&bbox=-77.031,-12.038,-76.894,-11.860", consulta)
                    .header("User-Agent", "MyHomeSJL/1.0 (busqueda de inmuebles en San Juan de Lurigancho)")
                    .accept(MediaType.APPLICATION_JSON).retrieve().body(JsonNode.class);
        } catch (RestClientException excepcion) {
            throw noDisponible();
        }
        if (respuesta == null || !respuesta.path("features").isArray()) { throw noDisponible(); }
        List<ResultadoDireccion> resultados = new ArrayList<>();
        for (JsonNode elemento : respuesta.path("features")) {
            JsonNode coordenadas = elemento.path("geometry").path("coordinates");
            if (!"Point".equals(elemento.path("geometry").path("type").stringValue())
                    || coordenadas.size() < 2 || !coordenadas.get(0).isNumber() || !coordenadas.get(1).isNumber()) { continue; }
            double longitud = coordenadas.get(0).doubleValue();
            double latitud = coordenadas.get(1).doubleValue();
            if (!territorio.contiene(latitud, longitud)) { continue; }
            var partes = new LinkedHashSet<String>();
            for (String campo : List.of("name", "street", "housenumber", "district", "city")) {
                String parte = elemento.path("properties").path(campo).stringValue("").strip();
                if (!parte.isEmpty()) { partes.add(parte); }
            }
            String etiqueta = partes.isEmpty() ? "Punto encontrado en San Juan de Lurigancho" : String.join(", ", partes);
            JsonNode propiedades = elemento.path("properties");
            resultados.add(new ResultadoDireccion(etiqueta.substring(0, Math.min(220, etiqueta.length())), latitud, longitud,
                    propiedades.path("street").stringValue(""), propiedades.path("housenumber").stringValue("")));
            if (resultados.size() == 5) { break; }
        }
        List<ResultadoDireccion> encontrados = List.copyOf(resultados);
        synchronized (cache) {
            if (cache.size() >= 128) { cache.remove(cache.keySet().iterator().next()); }
            cache.put(clave, new EntradaCache(ahora.plus(Duration.ofHours(24)), encontrados));
        }
        return encontrados;
    }

    private static RestClient crearCliente() {
        var conexion = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3))
                .followRedirects(HttpClient.Redirect.NEVER).build();
        var solicitudes = new JdkClientHttpRequestFactory(conexion);
        solicitudes.setReadTimeout(Duration.ofSeconds(5));
        return RestClient.builder().requestFactory(solicitudes).build();
    }

    private static ExcepcionOperacion noDisponible() {
        return new ExcepcionOperacion(HttpStatus.SERVICE_UNAVAILABLE,
                "La búsqueda de direcciones no está disponible. Puedes colocar el punto en el mapa o ingresar sus coordenadas.");
    }
}
