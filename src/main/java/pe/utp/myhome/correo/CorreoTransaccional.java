package pe.utp.myhome.correo;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.Validaciones;
import tools.jackson.databind.JsonNode;

@Component
public class CorreoTransaccional {
    private static final Logger REGISTRO = LoggerFactory.getLogger(CorreoTransaccional.class);
    private static final URI API_MAILJET = URI.create("https://api.mailjet.com/v3.1/send");
    private static final Pattern CARACTERES_DE_LISTA = Pattern.compile("[<>(),;:\\[\\]\\\\\\p{Cntrl}]");
    private static final String NOMBRE_REMITENTE = "My Home";
    private static final String REMITENTE_CAPTURA = "captura@example.invalid";
    private final String autenticacionMailjet;
    private final String direccionRemitente;
    private final URI origenAplicacion;
    private final URI destinoCaptura;
    private final RestClient cliente;

    public enum Resultado { ENVIADO, REINTENTAR, RECHAZADO }

    public record Contenido(String asunto, String texto, String html) {
        @Override public String toString() { return "Contenido[protegido]"; }
    }

    public record Envio(String remitente, String destino, Contenido contenido, String clave) {
        @Override public String toString() { return "Envio[contenido protegido]"; }
    }

    private record DireccionMailjet(@JsonProperty("Email") String correo,
                                   @JsonProperty("Name") @JsonInclude(JsonInclude.Include.NON_NULL) String nombre) {
        @Override public String toString() { return "DireccionMailjet[protegida]"; }
    }

    private record MensajeMailjet(@JsonProperty("From") DireccionMailjet remitente,
                                 @JsonProperty("To") List<DireccionMailjet> destinatarios,
                                 @JsonProperty("Subject") String asunto,
                                 @JsonProperty("TextPart") String texto,
                                 @JsonProperty("HTMLPart") @JsonInclude(JsonInclude.Include.NON_NULL) String html,
                                 @JsonProperty("CustomID") String identificador,
                                 @JsonProperty("TrackOpens") String seguimientoAperturas,
                                 @JsonProperty("TrackClicks") String seguimientoClics) {
        @Override public String toString() { return "MensajeMailjet[contenido protegido]"; }
    }

    private record SolicitudMailjet(@JsonProperty("Messages") List<MensajeMailjet> mensajes) { }

    private record MensajeCaptura(@JsonProperty("from") String remitente, @JsonProperty("to") List<String> destinatarios,
                                  @JsonProperty("subject") String asunto, @JsonProperty("text") String texto,
                                  @JsonProperty("html") @JsonInclude(JsonInclude.Include.NON_NULL) String html) {
        @Override public String toString() { return "MensajeCaptura[contenido protegido]"; }
    }

    @Autowired
    public CorreoTransaccional(@Value("${myhome.mailjet.api-key:}") String claveApi,
                              @Value("${myhome.mailjet.secret-key:}") String claveSecreta,
                              @Value("${myhome.mailjet.remitente:}") String remitente,
                              @Value("${myhome.correo.url-publica:}") String origenAplicacion,
                              @Value("${myhome.correo.captura-url:}") String captura) {
        this(claveApi, claveSecreta, remitente, origenAplicacion, captura, crearCliente());
    }

    CorreoTransaccional(String claveApi, String claveSecreta, String remitente, String origenAplicacion,
                        String captura, RestClient cliente) {
        this.origenAplicacion = origenAplicacion.isBlank() ? null : origen(origenAplicacion, false);
        this.destinoCaptura = captura.isBlank() ? null : origen(captura, true).resolve("/emails");
        this.cliente = cliente;
        this.autenticacionMailjet = destinoCaptura == null ? codificarCredenciales(claveApi, claveSecreta) : "";
        this.direccionRemitente = destinoCaptura == null ? remitenteMailjet(remitente) : REMITENTE_CAPTURA;
    }

    public boolean disponible() {
        return origenAplicacion != null && (destinoCaptura != null || !direccionRemitente.isEmpty() && !autenticacionMailjet.isEmpty());
    }

    public String enlace(String ruta) { return origenAplicacion.resolve(ruta).toASCIIString(); }

    public Envio preparar(String destino, Contenido contenido, String identificador) {
        String remitente = direccionRemitente.isEmpty() ? "" : NOMBRE_REMITENTE + " <" + direccionRemitente + ">";
        return new Envio(remitente, destino, contenido, identificador);
    }

    public Envio prepararReintentoLegado(String destino, String asunto, String texto, String identificador) {
        return preparar(destino, new Contenido(asunto, texto, null), identificador);
    }

    public Resultado enviar(Envio envio) {
        if (!disponible()) { return Resultado.REINTENTAR; }
        return destinoCaptura == null ? enviarPorMailjet(envio) : enviarACaptura(envio);
    }

    private Resultado enviarPorMailjet(Envio envio) {
        if (!StringUtils.hasText(envio.clave()) || envio.clave().length() > 64) { return Resultado.RECHAZADO; }
        try {
            // Los avisos pendientes pueden tener guardado el remitente del proveedor anterior.
            var remitente = new DireccionMailjet(direccionRemitente, NOMBRE_REMITENTE);
            var destino = new DireccionMailjet(direccionSimple(envio.destino()), null);
            var contenido = envio.contenido();
            var mensaje = new MensajeMailjet(remitente, List.of(destino), contenido.asunto(), contenido.texto(),
                    contenido.html(), envio.clave(), "disabled", "disabled");
            return cliente.post().uri(API_MAILJET).contentType(MediaType.APPLICATION_JSON)
                    .headers(cabeceras -> cabeceras.setBasicAuth(autenticacionMailjet))
                    .body(new SolicitudMailjet(List.of(mensaje)))
                    .exchange((solicitud, respuesta) -> respuesta.getStatusCode().is2xxSuccessful()
                            ? resultadoMensajeMailjet(respuesta.bodyTo(JsonNode.class))
                            : resultadoHttpMailjet(respuesta.getStatusCode().value()));
        } catch (ExcepcionOperacion excepcion) {
            return Resultado.RECHAZADO;
        } catch (RestClientException excepcion) {
            return Resultado.REINTENTAR;
        }
    }

    private static Resultado resultadoMensajeMailjet(JsonNode datos) {
        if (datos == null) { return Resultado.REINTENTAR; }
        JsonNode mensaje = datos.path("Messages").path(0);
        String estado = mensaje.path("Status").stringValue("");
        if ("success".equals(estado)) {
            JsonNode destino = mensaje.path("To").path(0);
            return destino.path("MessageID").longValue(0) > 0 || !destino.path("MessageUUID").stringValue("").isBlank()
                    ? Resultado.ENVIADO : Resultado.REINTENTAR;
        }
        if ("error".equals(estado)) {
            for (JsonNode error : mensaje.path("Errors")) {
                if (resultadoHttpMailjet(error.path("StatusCode").intValue(0)) == Resultado.RECHAZADO) {
                    return Resultado.RECHAZADO;
                }
            }
        }
        return Resultado.REINTENTAR;
    }

    private static Resultado resultadoHttpMailjet(int estado) {
        if (estado == 401) {
            REGISTRO.warn("Mailjet rechazó la autenticación. Revisa MYHOME_MAILJET_API_KEY y MYHOME_MAILJET_SECRET_KEY.");
            return Resultado.REINTENTAR;
        }
        if (estado == 403) {
            REGISTRO.warn("Mailjet no autorizó el envío. Revisa que el remitente esté activo para la API Key configurada.");
            return Resultado.REINTENTAR;
        }
        return estado < 400 || estado == 408 || estado == 409 || estado == 429 || estado >= 500
                ? Resultado.REINTENTAR : Resultado.RECHAZADO;
    }

    private Resultado enviarACaptura(Envio envio) {
        try {
            return cliente.post().uri(destinoCaptura).contentType(MediaType.APPLICATION_JSON)
                    .header("Idempotency-Key", envio.clave())
                    .body(new MensajeCaptura(envio.remitente(), List.of(envio.destino()), envio.contenido().asunto(),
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
            return Resultado.REINTENTAR;
        }
    }

    private static String codificarCredenciales(String claveApi, String claveSecreta) {
        if (claveApi.isBlank() || claveSecreta.isBlank()) { return ""; }
        try {
            return HttpHeaders.encodeBasicAuth(claveApi.strip(), claveSecreta.strip(), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException excepcion) {
            throw new IllegalArgumentException("Revisa el formato de MYHOME_MAILJET_API_KEY y MYHOME_MAILJET_SECRET_KEY.");
        }
    }

    private static String remitenteMailjet(String valor) {
        if (valor.isBlank()) { return ""; }
        try {
            return direccionSimple(valor);
        } catch (ExcepcionOperacion excepcion) {
            throw new IllegalArgumentException("MYHOME_MAILJET_REMITENTE debe ser una dirección de correo individual.");
        }
    }

    private static String direccionSimple(String valor) {
        String direccion = Validaciones.correo(valor);
        if (CARACTERES_DE_LISTA.matcher(direccion).find()) {
            throw ExcepcionOperacion.datosInvalidos("Ingresa una dirección de correo individual.");
        }
        return direccion;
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
                        + "como http://127.0.0.1:9011. Déjala vacía para usar Mailjet."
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
