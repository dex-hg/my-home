package pe.utp.myhome.moderacion;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Component
public class ClienteGemini {
    public enum Modo { MESA, ASISTIDO, AUTOMATICO }

    private static final URI INTERACCIONES = URI.create("https://generativelanguage.googleapis.com/v1beta/interactions");
    private final Modo modo;
    private final String clave;
    private final String modelo;
    private final URI destino;
    private final RestClient cliente;
    private final JsonMapper json = JsonMapper.shared();

    public ClienteGemini(@Value("${myhome.gemini.modo:mesa}") String modo,
                         @Value("${myhome.gemini.api.key:}") String clave,
                         @Value("${myhome.gemini.modelo:gemini-3.5-flash-lite}") String modelo,
                         @Value("${myhome.gemini.captura-url:}") String captura) {
        this.modo = leerModo(modo);
        this.clave = captura.isBlank() ? clave.strip() : "";
        if (!modelo.matches("gemini-[a-z0-9.-]{1,60}")) {
            throw new IllegalArgumentException("El identificador del modelo de Gemini no es válido.");
        }
        this.modelo = modelo;
        destino = captura.isBlank() ? INTERACCIONES : destinoDeCaptura(captura);
        var conexion = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4))
                .followRedirects(HttpClient.Redirect.NEVER).build();
        var peticiones = new JdkClientHttpRequestFactory(conexion);
        peticiones.setReadTimeout(Duration.ofSeconds(20));
        cliente = RestClient.builder().requestFactory(peticiones).build();
    }

    public Modo modo() { return modo; }
    public String version(String pauta) { return modelo + "/" + pauta; }

    private static Modo leerModo(String configurado) {
        String valor = configurado.replace("\u200B", "").strip().toUpperCase(Locale.ROOT);
        try {
            return Modo.valueOf(valor);
        } catch (IllegalArgumentException excepcion) {
            throw new IllegalArgumentException("myhome.gemini.modo debe ser mesa, asistido o automatico.");
        }
    }

    public JsonNode analizar(String instrucciones, String texto, byte[] jpeg, Map<String, Object> esquema) {
        if (modo == Modo.MESA || (destino.equals(INTERACCIONES) && clave.isEmpty())) { return null; }
        Map<String, String> entrada = Map.of("type", "text", "text", texto);
        var entradas = jpeg == null ? List.of(entrada) : List.of(entrada,
                Map.of("type", "image", "mime_type", "image/jpeg", "data", Base64.getEncoder().encodeToString(jpeg)));
        try {
            var peticion = cliente.post().uri(destino).header("Api-Revision", "2026-05-20")
                    .contentType(MediaType.APPLICATION_JSON);
            if (destino.equals(INTERACCIONES)) { peticion.header("x-goog-api-key", clave); }
            JsonNode resultado = peticion.body(Map.of(
                    "model", modelo, "input", entradas, "store", false, "system_instruction", instrucciones,
                    "generation_config", Map.of("max_output_tokens", 800),
                    "response_format", Map.of("type", "text", "mime_type", "application/json", "schema", esquema)))
                    .retrieve().body(JsonNode.class);
            return leerSalida(resultado);
        } catch (RestClientException | JacksonException excepcion) {
            return null;
        }
    }

    private JsonNode leerSalida(JsonNode resultado) {
        if (resultado == null || !"completed".equals(resultado.path("status").stringValue())) { return null; }
        StringBuilder salida = new StringBuilder();
        for (JsonNode paso : resultado.path("steps")) {
            if (!"model_output".equals(paso.path("type").stringValue())) { continue; }
            for (JsonNode parte : paso.path("content")) {
                if ("text".equals(parte.path("type").stringValue())) {
                    salida.append(parte.path("text").stringValue(""));
                }
            }
        }
        if (salida.isEmpty() || salida.length() > 8192) { return null; }
        JsonNode objeto = json.readTree(salida.toString());
        return objeto != null && objeto.isObject() ? objeto : null;
    }

    private URI destinoDeCaptura(String captura) {
        URI origen = URI.create(captura);
        if (!"http".equals(origen.getScheme()) || !"127.0.0.1".equals(origen.getHost())
                || origen.getPort() < 1 || origen.getRawUserInfo() != null || origen.getRawQuery() != null
                || origen.getFragment() != null || !List.of("", "/").contains(origen.getPath())) {
            throw new IllegalArgumentException("La captura de Gemini requiere un origen HTTP en 127.0.0.1.");
        }
        return origen.resolve("/v1beta/interactions");
    }
}
