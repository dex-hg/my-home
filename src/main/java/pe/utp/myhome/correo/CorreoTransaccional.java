package pe.utp.myhome.correo;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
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
    private final URI enlacePublico;
    private final URI endpoint;
    private final RestClient cliente;

    public enum Resultado { ENVIADO, REINTENTAR, RECHAZADO }

    private record Mensaje(@JsonProperty("from") String remitente, @JsonProperty("to") List<String> destinatarios,
                           @JsonProperty("subject") String asunto, @JsonProperty("text") String texto) {
        @Override public String toString() { return "Mensaje[contenido protegido]"; }
    }

    @Autowired
    public CorreoTransaccional(@Value("${myhome.resend.api.key:}") String clave,
                              @Value("${myhome.resend.remitente:}") String remitente,
                              @Value("${myhome.correo.url-publica:}") String enlacePublico,
                              @Value("${myhome.correo.captura-url:}") String captura) {
        this(clave, remitente, enlacePublico, captura, crearCliente());
    }

    CorreoTransaccional(String clave, String remitente, String enlacePublico, String captura, RestClient cliente) {
        boolean local = !captura.isBlank();
        this.clave = local ? "" : clave.strip();
        this.remitente = remitente.strip();
        this.enlacePublico = enlacePublico.isBlank() ? null : origen(enlacePublico, local);
        this.endpoint = local ? origen(captura, true).resolve("/emails") : API_RESEND;
        this.cliente = cliente;
    }

    public boolean disponible() {
        return enlacePublico != null && !remitente.isEmpty() && (!API_RESEND.equals(endpoint) || !clave.isEmpty());
    }

    public String enlace(String ruta) { return enlacePublico.resolve(ruta).toASCIIString(); }

    public Resultado enviar(String correo, String asunto, String texto, String identificador) {
        if (!disponible()) { return Resultado.REINTENTAR; }
        try {
            return cliente.post().uri(endpoint).contentType(MediaType.APPLICATION_JSON)
                    .headers(cabeceras -> { if (!clave.isEmpty()) { cabeceras.setBearerAuth(clave); } })
                    .header("Idempotency-Key", identificador)
                    .body(new Mensaje(remitente, List.of(correo), asunto, texto))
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

    private static URI origen(String valor, boolean local) {
        try {
            URI uri = URI.create(valor.strip());
            String esquema = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            if (uri.getHost() != null && uri.getUserInfo() == null && uri.getQuery() == null && uri.getFragment() == null
                    && (uri.getPath().isEmpty() || "/".equals(uri.getPath()))
                    && (local ? "127.0.0.1".equals(uri.getHost()) && "http".equals(esquema) : "https".equals(esquema))) {
                return uri;
            }
        } catch (IllegalArgumentException ignorada) { }
        throw new IllegalArgumentException(local ? "La captura de correo requiere un origen HTTP en 127.0.0.1."
                : "myhome.correo.url-publica requiere un origen HTTPS.");
    }

    private static RestClient crearCliente() {
        var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).followRedirects(HttpClient.Redirect.NEVER).build();
        var solicitudes = new JdkClientHttpRequestFactory(http);
        solicitudes.setReadTimeout(Duration.ofSeconds(5));
        return RestClient.builder().requestFactory(solicitudes).build();
    }
}
