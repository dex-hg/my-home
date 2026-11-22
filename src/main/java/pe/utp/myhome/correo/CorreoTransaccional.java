package pe.utp.myhome.correo;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMultipart;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;
import org.eclipse.angus.mail.smtp.SMTPAddressFailedException;
import org.eclipse.angus.mail.smtp.SMTPSendFailedException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;

@Component
public class CorreoTransaccional {
    private static final Logger REGISTRO = LoggerFactory.getLogger(CorreoTransaccional.class);
    private static final Pattern CUOTA_GMAIL = Pattern.compile("^550[ -]5\\.4\\.5\\b");
    private static final String REMITENTE_CAPTURA = "My Home <captura@example.invalid>";
    private final String remitente;
    private final URI origenAplicacion;
    private final URI destinoCaptura;
    private final RestClient clienteCaptura;
    private final JavaMailSenderImpl clienteSmtp;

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
    public CorreoTransaccional(@Value("${myhome.correo.url-publica:}") String origenAplicacion,
                              @Value("${myhome.correo.captura-url:}") String captura,
                              ObjectProvider<JavaMailSenderImpl> clienteSmtp) {
        this(origenAplicacion, captura, clienteSmtp.getIfAvailable(), crearClienteCaptura());
    }

    CorreoTransaccional(String origenAplicacion, String captura, JavaMailSenderImpl clienteSmtp, RestClient clienteCaptura) {
        this.origenAplicacion = origenAplicacion.isBlank() ? null : origen(origenAplicacion, false);
        this.destinoCaptura = captura.isBlank() ? null : origen(captura, true).resolve("/emails");
        this.clienteCaptura = clienteCaptura;
        this.clienteSmtp = clienteSmtp;
        this.remitente = destinoCaptura != null ? REMITENTE_CAPTURA : remitenteSmtp(clienteSmtp);
    }

    public boolean disponible() {
        return origenAplicacion != null && (destinoCaptura != null
                || clienteSmtp != null && !remitente.isEmpty() && StringUtils.hasText(clienteSmtp.getPassword()));
    }

    public String enlace(String ruta) { return origenAplicacion.resolve(ruta).toASCIIString(); }

    public Envio preparar(String destino, Contenido contenido, String identificador) {
        return new Envio(remitente, destino, contenido, identificador);
    }

    public Envio prepararReintentoLegado(String destino, String asunto, String texto, String identificador) {
        return preparar(destino, new Contenido(asunto, texto, null), identificador);
    }

    public Resultado enviar(Envio envio) {
        if (!disponible()) { return Resultado.REINTENTAR; }
        return destinoCaptura == null ? enviarPorSmtp(envio) : enviarACaptura(envio);
    }

    private Resultado enviarPorSmtp(Envio envio) {
        try {
            String codificacion = StandardCharsets.UTF_8.name();
            var mensaje = clienteSmtp.createMimeMessage();
            var constructor = new MimeMessageHelper(mensaje, codificacion);
            // Los avisos pendientes pueden tener guardado el remitente del proveedor anterior.
            constructor.setFrom(remitente);
            constructor.setTo(direccionSimple(envio.destino()));
            constructor.setSubject(envio.contenido().asunto());
            if (envio.contenido().html() == null) {
                constructor.setText(envio.contenido().texto());
            } else {
                var texto = new MimeBodyPart();
                texto.setText(envio.contenido().texto(), codificacion);
                var html = new MimeBodyPart();
                html.setText(envio.contenido().html(), codificacion, "html");
                var formatos = new MimeMultipart("alternative");
                formatos.addBodyPart(texto);
                formatos.addBodyPart(html);
                mensaje.setContent(formatos);
            }
            var identificador = UUID.nameUUIDFromBytes(envio.clave().getBytes(StandardCharsets.UTF_8));
            String cuenta = clienteSmtp.getUsername();
            mensaje.setHeader("Message-ID", "<" + identificador + cuenta.substring(cuenta.lastIndexOf('@')) + ">");
            clienteSmtp.send(mensaje);
            return Resultado.ENVIADO;
        } catch (MessagingException excepcion) {
            return Resultado.RECHAZADO;
        } catch (MailAuthenticationException excepcion) {
            REGISTRO.warn("Gmail rechazó la autenticación SMTP. Revisa MYHOME_CORREO_SMTP_USUARIO y MYHOME_CORREO_SMTP_CONTRASENA.");
            return Resultado.REINTENTAR;
        } catch (MailSendException excepcion) {
            return resultadoSmtp(excepcion);
        } catch (MailException excepcion) {
            return Resultado.REINTENTAR;
        }
    }

    private static Resultado resultadoSmtp(MailSendException excepcion) {
        var fallos = excepcion.getMessageExceptions();
        // Cada llamada envía un solo mensaje a un solo destinatario.
        for (Throwable causa = fallos.length == 0 ? excepcion.getCause() : fallos[0];
                causa != null; causa = causa.getCause()) {
            int codigo = switch (causa) {
                case SMTPAddressFailedException fallo -> fallo.getReturnCode();
                case SMTPSendFailedException fallo -> fallo.getReturnCode();
                default -> 0;
            };
            if (codigo >= 400) {
                REGISTRO.debug("Gmail respondió con el código SMTP {}.", codigo);
                String respuesta = causa.getMessage();
                boolean cuotaAgotada = respuesta != null && CUOTA_GMAIL.matcher(respuesta).find();
                return codigo >= 500 && !cuotaAgotada ? Resultado.RECHAZADO : Resultado.REINTENTAR;
            }
        }
        return Resultado.REINTENTAR;
    }

    private Resultado enviarACaptura(Envio envio) {
        try {
            return clienteCaptura.post().uri(destinoCaptura).contentType(MediaType.APPLICATION_JSON)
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
            return Resultado.REINTENTAR;
        }
    }

    private static String remitenteSmtp(JavaMailSenderImpl clienteSmtp) {
        if (clienteSmtp == null || !StringUtils.hasText(clienteSmtp.getUsername())) { return ""; }
        String usuario = clienteSmtp.getUsername();
        try {
            return "My Home <" + direccionSimple(usuario).getAddress() + ">";
        } catch (AddressException excepcion) {
            throw new IllegalArgumentException("MYHOME_CORREO_SMTP_USUARIO debe ser la dirección completa de la cuenta de Gmail.");
        }
    }

    private static InternetAddress direccionSimple(String valor) throws AddressException {
        var direccion = new InternetAddress(valor, true);
        direccion.validate();
        if (direccion.isGroup() || !valor.equals(direccion.getAddress())) { throw new AddressException(); }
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
                        + "como http://127.0.0.1:9011. Déjala vacía para usar Gmail."
                : "myhome.correo.url-publica (MYHOME_CORREO_URL_PUBLICA) debe ser el origen HTTPS de My Home "
                        + "o una dirección HTTP local, como http://localhost:8080. Escribe solo esquema, host y puerto.");
    }

    private static RestClient crearClienteCaptura() {
        var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).followRedirects(HttpClient.Redirect.NEVER).build();
        var solicitudes = new JdkClientHttpRequestFactory(http);
        solicitudes.setReadTimeout(Duration.ofSeconds(5));
        return RestClient.builder().requestFactory(solicitudes).build();
    }
}
