package pe.utp.myhome.correo;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;

@Component
public class CorreoTransaccional {
    private static final URI API_RESEND = URI.create("https://api.resend.com/emails");
    private final String clave;
    private final String remitente;
    private final URI origenAplicacion;
    private final URI destinoEnvio;
    private final RestClient cliente;

    public enum Resultado { ENVIADO, REINTENTAR, RECHAZADO }

    public record Contenido(String asunto, String texto, String html) {
        @Override public String toString() { return "Contenido[protegido]"; }
    }

    public record Envio(String remitente, String destino, Contenido contenido, String clave) {
        @Override public String toString() { return "Envio[contenido protegido]"; }
    }

    private record Mensaje(@JsonProperty("from") String remitente, @JsonProperty("to") List<String> destinatarios,
                           @JsonProperty("subject") String asunto, @JsonProperty("text") String texto,
                           @JsonProperty("html") @JsonInclude(JsonInclude.Include.NON_NULL) String html) {
        @Override public String toString() { return "Mensaje[contenido protegido]"; }
    }

    @Autowired
    public CorreoTransaccional(@Value("${myhome.resend.api.key:}") String clave,
                              @Value("${myhome.resend.remitente:}") String remitente,
                              @Value("${myhome.correo.url-publica:}") String origenAplicacion,
                              @Value("${myhome.correo.captura-url:}") String captura) {
        this(clave, remitente, origenAplicacion, captura, crearCliente());
    }

    CorreoTransaccional(String clave, String remitente, String origenAplicacion, String captura, RestClient cliente) {
        boolean capturaActiva = !captura.isBlank();
        this.clave = capturaActiva ? "" : clave.strip();
        this.remitente = remitente.strip();
        this.origenAplicacion = origenAplicacion.isBlank() ? null : origen(origenAplicacion, false);
        this.destinoEnvio = capturaActiva ? origen(captura, true).resolve("/emails") : API_RESEND;
        this.cliente = cliente;
    }

    public boolean disponible() {
        return origenAplicacion != null && !remitente.isEmpty() && (!API_RESEND.equals(destinoEnvio) || !clave.isEmpty());
    }

    public String enlace(String ruta) { return origenAplicacion.resolve(ruta).toASCIIString(); }

    public Envio preparar(String destino, Contenido contenido, String identificador) {
        int inicio = remitente.lastIndexOf('<');
        String direccion = inicio >= 0 && remitente.endsWith(">")
                ? remitente.substring(inicio + 1, remitente.length() - 1).strip() : remitente;
        return new Envio("My Home <" + direccion + ">", destino, contenido, identificador);
    }

    public Envio prepararReintentoLegado(String destino, String asunto, String texto, String identificador) {
        return new Envio(remitente, destino, new Contenido(asunto, texto, null), identificador);
    }

    public Resultado enviar(Envio envio) {
        if (!disponible()) { return Resultado.REINTENTAR; }
        try {
            return cliente.post().uri(destinoEnvio).contentType(MediaType.APPLICATION_JSON)
                    .headers(cabeceras -> { if (!clave.isEmpty()) { cabeceras.setBearerAuth(clave); } })
                    .header("Idempotency-Key", envio.clave())
                    .body(new Mensaje(envio.remitente(), List.of(envio.destino()), envio.contenido().asunto(),
                            envio.contenido().texto(), envio.contenido().html()))
                    .exchange((solicitud, respuesta) -> {
                        int estado = respuesta.getStatusCode().value();
                        if (respuesta.getStatusCode().is2xxSuccessful()) {
                            JsonNode datos = respuesta.bodyTo(JsonNode.class);
                            return datos != null && !datos.path("id").stringValue("").isBlank()
                                    ? Resultado.ENVIADO : Resultado.REINTENTAR;
                        }
                        return estado == 408 || estado == 409 || estado == 429 || estado >= 500
                                ? Resultado.REINTENTAR : Resultado.RECHAZADO;
                    });
        } catch (RestClientException excepcion) {
            // El proveedor puede incluir el cuerpo o datos de la solicitud en su error.
            return Resultado.REINTENTAR;
        }
    }

    private static URI origen(String valor, boolean esCaptura) {
        try {
            URI uri = URI.create(valor.strip());
            String host = uri.getHost();
            boolean http = "http".equalsIgnoreCase(uri.getScheme());
            boolean hostLocal = "127.0.0.1".equals(host);
            boolean direccionPermitida = esCaptura ? http && hostLocal
                    : "https".equalsIgnoreCase(uri.getScheme())
                            || (http && (hostLocal || "localhost".equalsIgnoreCase(host)));
            if (direccionPermitida && host != null && uri.getRawUserInfo() == null
                    && uri.getRawQuery() == null && uri.getRawFragment() == null
                    && (uri.getRawPath().isEmpty() || "/".equals(uri.getRawPath()))
                    && uri.getPort() != 0 && uri.getPort() <= 65535) {
                return uri;
            }
        } catch (IllegalArgumentException ignorada) { }
        throw new IllegalArgumentException(esCaptura
                ? "myhome.correo.captura-url (MYHOME_CORREO_CAPTURA_URL) debe ser un origen HTTP en 127.0.0.1, "
                        + "como http://127.0.0.1:9011. Déjala vacía para usar Resend."
                : "myhome.correo.url-publica (MYHOME_CORREO_URL_PUBLICA) debe ser el origen HTTPS de My Home "
                        + "o una dirección HTTP local, como http://localhost:8080. Escribe solo esquema, host y puerto.");
    }

    private static RestClient crearCliente() {
        var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).followRedirects(HttpClient.Redirect.NEVER).build();
        var solicitudes = new JdkClientHttpRequestFactory(http);
        solicitudes.setReadTimeout(Duration.ofSeconds(5));
        return RestClient.builder().requestFactory(solicitudes).build();
    }
}
