package pe.utp.myhome.correo;

import jakarta.mail.Address;
import jakarta.mail.AuthenticationFailedException;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.SendFailedException;
import jakarta.mail.Session;
import jakarta.mail.Transport;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import java.util.ArrayList;
import java.util.List;
import org.eclipse.angus.mail.smtp.SMTPAddressFailedException;
import org.eclipse.angus.mail.smtp.SMTPSendFailedException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.mail.autoconfigure.MailSenderAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.io.support.ResourcePropertySource;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import pe.utp.myhome.correo.CorreoTransaccional.Contenido;
import pe.utp.myhome.correo.CorreoTransaccional.Envio;
import pe.utp.myhome.correo.CorreoTransaccional.Resultado;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.headerDoesNotExist;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class CorreoTransaccionalTest {
    private static final String CLAVE_FICTICIA = "clave-de-pruebas";
    private static final String REMITENTE_FICTICIO = "avisos@example.invalid";
    private static final String DESTINATARIO_FICTICIO = "destino@example.invalid";
    private static final String ORIGEN_LOCAL = "http://127.0.0.1:8080";
    private static final String RUTA_AVISO = "/notificaciones/enlace?id=1";
    private static final Contenido CONTENIDO = new Contenido("Confirmación de la visita",
            "Visita confirmada para el miércoles.", "<p>Visita confirmada para el miércoles.</p>");

    @Test
    void configuraGmailConLasVariablesDeEntornoYStarttlsObligatorio() throws Exception {
        var propiedades = new ResourcePropertySource("classpath:application.properties");
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(MailSenderAutoConfiguration.class))
                .withUserConfiguration(CorreoTransaccional.class)
                .withInitializer(contexto -> contexto.getEnvironment().getPropertySources().addLast(propiedades))
                .withPropertyValues("MYHOME_CORREO_SMTP_USUARIO=" + REMITENTE_FICTICIO,
                        "MYHOME_CORREO_SMTP_CONTRASENA=" + CLAVE_FICTICIA,
                        "MYHOME_CORREO_URL_PUBLICA=" + ORIGEN_LOCAL, "MYHOME_CORREO_CAPTURA_URL=")
                .run(contexto -> {
                    var smtp = contexto.getBean(JavaMailSenderImpl.class);
                    assertThat(smtp.getHost()).isEqualTo("smtp.gmail.com");
                    assertThat(smtp.getPort()).isEqualTo(587);
                    assertThat(smtp.getUsername()).isEqualTo(REMITENTE_FICTICIO);
                    assertThat(smtp.getPassword()).isEqualTo(CLAVE_FICTICIA);
                    assertThat(smtp.getJavaMailProperties())
                            .containsEntry("mail.smtp.auth", "true")
                            .containsEntry("mail.smtp.starttls.enable", "true")
                            .containsEntry("mail.smtp.starttls.required", "true")
                            .containsEntry("mail.smtp.ssl.checkserveridentity", "true");
                    assertThat(contexto.getBean(CorreoTransaccional.class).disponible()).isTrue();
                });
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://127.0.0.1:8080", "http://localhost:8080", "https://myhome.example.invalid"})
    void usaElOrigenDeMyHomeYEnviaTextoYHtmlPorSmtp(String origen) throws Exception {
        var smtp = new SmtpPruebas();
        var correo = new CorreoTransaccional(origen, "", smtp, clienteSinRed());

        assertThat(correo.disponible()).isTrue();
        assertThat(correo.enlace(RUTA_AVISO)).isEqualTo(origen + RUTA_AVISO);
        assertThat(correo.enviar(correo.preparar(DESTINATARIO_FICTICIO, CONTENIDO, "aviso-1"))).isEqualTo(Resultado.ENVIADO);

        var mensaje = smtp.intentos.getFirst();
        assertThat(mensaje.getFrom()).extracting(Address::toString).containsExactly("My Home <" + REMITENTE_FICTICIO + ">");
        assertThat(mensaje.getAllRecipients()).extracting(Address::toString).containsExactly(DESTINATARIO_FICTICIO);
        assertThat(mensaje.getSubject()).isEqualTo(CONTENIDO.asunto());
        assertThat(mensaje.isMimeType("multipart/alternative")).isTrue();
        var formatos = (MimeMultipart) mensaje.getContent();
        assertThat(formatos.getCount()).isEqualTo(2);
        assertThat(formatos.getBodyPart(0).isMimeType("text/plain")).isTrue();
        assertThat(formatos.getBodyPart(0).getContent()).isEqualTo(CONTENIDO.texto());
        assertThat(formatos.getBodyPart(1).isMimeType("text/html")).isTrue();
        assertThat(formatos.getBodyPart(1).getContent()).isEqualTo(CONTENIDO.html());
    }

    @Test
    void reintentaAvisosAnterioresDesdeLaCuentaActualConElMismoIdentificador() throws Exception {
        var smtp = new SmtpPruebas();
        var correo = new CorreoTransaccional(ORIGEN_LOCAL, "", smtp, clienteSinRed());
        var anterior = new Envio("Anterior <anterior@example.invalid>", DESTINATARIO_FICTICIO,
                new Contenido(CONTENIDO.asunto(), CONTENIDO.texto(), null), "aviso/anterior");

        smtp.fallo = new MessagingException("Fallo ficticio de conexión.");
        assertThat(correo.enviar(anterior)).isEqualTo(Resultado.REINTENTAR);
        smtp.fallo = null;
        assertThat(correo.enviar(anterior)).isEqualTo(Resultado.ENVIADO);

        var reintento = smtp.intentos.getLast();
        assertThat(reintento.getFrom()).extracting(Address::toString).containsExactly("My Home <" + REMITENTE_FICTICIO + ">");
        assertThat(reintento.getMessageID()).isNotBlank().isEqualTo(smtp.intentos.getFirst().getMessageID());
        assertThat(reintento.isMimeType("text/plain")).isTrue();
        assertThat(reintento.getContent()).isEqualTo(CONTENIDO.texto());
    }

    @ParameterizedTest
    @CsvSource({"450, REINTENTAR", "550, RECHAZADO"})
    void interpretaLaRespuestaSmtpParaElDestinatario(int codigo, Resultado resultado) throws Exception {
        var smtp = new SmtpPruebas();
        var correo = new CorreoTransaccional(ORIGEN_LOCAL, "", smtp, clienteSinRed());
        var respuesta = new SMTPAddressFailedException(new InternetAddress(DESTINATARIO_FICTICIO),
                "RCPT TO", codigo, "Fallo ficticio del destinatario.");
        smtp.fallo = new SendFailedException("No se pudo enviar.", respuesta, null, null, null);

        assertThat(correo.enviar(correo.preparar(DESTINATARIO_FICTICIO, CONTENIDO, "aviso-2"))).isEqualTo(resultado);
    }

    @Test
    void permiteReintentarCuandoGmailAgotaSuCuota() {
        var smtp = new SmtpPruebas();
        var correo = new CorreoTransaccional(ORIGEN_LOCAL, "", smtp, clienteSinRed());
        smtp.fallo = new SMTPSendFailedException(".", 550, "550-5.4.5 Cuota de prueba", null, null, null, null);

        assertThat(correo.enviar(correo.preparar(DESTINATARIO_FICTICIO, CONTENIDO, "aviso-2"))).isEqualTo(Resultado.REINTENTAR);
    }

    @Test
    void devuelveUnFalloTemporalSiGmailRechazaLaAutenticacion() {
        var smtp = new SmtpPruebas();
        smtp.falloAutenticacion = true;
        var correo = new CorreoTransaccional(ORIGEN_LOCAL, "", smtp, clienteSinRed());

        assertThat(correo.enviar(correo.preparar(DESTINATARIO_FICTICIO, CONTENIDO, "aviso-2"))).isEqualTo(Resultado.REINTENTAR);
        assertThat(smtp.intentos).isEmpty();
    }

    @Test
    void mantieneElCorreoDesactivadoSiFaltaLaContrasena() {
        var smtp = new SmtpPruebas();
        smtp.setPassword(" ");
        var correo = new CorreoTransaccional(ORIGEN_LOCAL, "", smtp, clienteSinRed());

        assertThat(correo.disponible()).isFalse();
        assertThat(correo.enviar(correo.preparar(DESTINATARIO_FICTICIO, CONTENIDO, "aviso-2"))).isEqualTo(Resultado.REINTENTAR);
        assertThat(smtp.intentos).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"destino-incompleto", "Grupo: destino@example.invalid;", "Uno <destino@example.invalid>"})
    void rechazaDestinatariosQueNoSonDireccionesSimples(String destino) {
        var smtp = new SmtpPruebas();
        var correo = new CorreoTransaccional(ORIGEN_LOCAL, "", smtp, clienteSinRed());

        assertThat(correo.enviar(correo.preparar(destino, CONTENIDO, "aviso-2"))).isEqualTo(Resultado.RECHAZADO);
        assertThat(smtp.intentos).isEmpty();
    }

    @Test
    void daPrioridadALaCapturaLocalSinUsarLasCredencialesSmtp() {
        var constructor = RestClient.builder();
        var receptor = MockRestServiceServer.bindTo(constructor).build();
        receptor.expect(requestTo("http://127.0.0.1:9011/emails"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(headerDoesNotExist("Authorization"))
                .andExpect(jsonPath("$.from").value("My Home <captura@example.invalid>"))
                .andExpect(jsonPath("$.html").exists())
                .andRespond(withSuccess("{\"id\":\"envio-capturado\"}", MediaType.APPLICATION_JSON));

        var smtp = new SmtpPruebas();
        var correo = new CorreoTransaccional(ORIGEN_LOCAL, "http://127.0.0.1:9011", smtp, constructor.build());

        var contenido = new PlantillasCorreo("").crear("Prueba local", List.of("Mensaje ficticio"), null);
        assertThat(correo.enviar(correo.preparar(DESTINATARIO_FICTICIO, contenido, "aviso-capturado")))
                .isEqualTo(Resultado.ENVIADO);
        receptor.verify();
        assertThat(smtp.intentos).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://myhome.example.invalid", "http://127.0.0.1:8080/notificaciones",
        "http://localhost:65536", "https://myhome.example.invalid?dato=valor-ficticio"})
    void indicaLaVariableQueDebeCorregirseParaLosEnlaces(String origen) {
        var cliente = clienteSinRed();
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new CorreoTransaccional(origen, "", null, cliente))
                .withMessageContaining("MYHOME_CORREO_URL_PUBLICA")
                .withMessageNotContaining(origen);
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://captura.example.invalid", "http://localhost:9011", "http://127.0.0.1:9011/emails"})
    void indicaLaVariableQueDebeCorregirseSiLaCapturaNoEsLocal(String captura) {
        var cliente = clienteSinRed();
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new CorreoTransaccional(ORIGEN_LOCAL, captura, null, cliente))
                .withMessageContaining("MYHOME_CORREO_CAPTURA_URL")
                .withMessageNotContaining(captura);
    }

    private RestClient clienteSinRed() {
        var constructor = RestClient.builder();
        MockRestServiceServer.bindTo(constructor).build();
        return constructor.build();
    }

    private static class SmtpPruebas extends JavaMailSenderImpl {
        private final List<MimeMessage> intentos = new ArrayList<>();
        private MessagingException fallo;
        private boolean falloAutenticacion;

        SmtpPruebas() {
            setHost("127.0.0.1");
            setUsername(REMITENTE_FICTICIO);
            setPassword(CLAVE_FICTICIA);
        }

        @Override
        protected Transport getTransport(Session sesion) {
            return new Transport(sesion, null) {
                @Override
                protected boolean protocolConnect(String host, int puerto, String usuario, String contrasena)
                        throws MessagingException {
                    if (falloAutenticacion) { throw new AuthenticationFailedException("Autenticación simulada."); }
                    return true;
                }

                @Override
                public void sendMessage(Message mensaje, Address[] destinatarios) throws MessagingException {
                    intentos.add((MimeMessage) mensaje);
                    if (fallo != null) { throw fallo; }
                }
            };
        }
    }
}
