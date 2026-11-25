package pe.utp.myhome.correo;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.support.ResourcePropertySource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.web.client.RestClient;
import pe.utp.myhome.correo.CorreoTransaccional.Contenido;
import pe.utp.myhome.correo.CorreoTransaccional.Envio;
import pe.utp.myhome.correo.CorreoTransaccional.Resultado;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.headerDoesNotExist;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class CorreoTransaccionalTest {
    private static final String API_MAILJET = "https://api.mailjet.com/v3.1/send";
    private static final String CLAVE_API = "api-de-pruebas";
    private static final String CLAVE_SECRETA = "secreto-de-pruebas";
    private static final String REMITENTE_FICTICIO = "avisos@example.invalid";
    private static final String DESTINATARIO_FICTICIO = "destino@example.invalid";
    private static final String ORIGEN_LOCAL = "http://127.0.0.1:8080";
    private static final String RUTA_AVISO = "/notificaciones/enlace?id=1";
    private static final Contenido CONTENIDO = new Contenido("Confirmación de la visita",
            "Visita confirmada para el miércoles.", "<p>Visita confirmada para el miércoles.</p>");

    @Test
    void cargaLasClavesDelEntornoYConservaElRemitentePredeterminado() throws Exception {
        var propiedades = new ResourcePropertySource("classpath:application.properties");
        new ApplicationContextRunner()
                .withUserConfiguration(CorreoTransaccional.class)
                .withInitializer(contexto -> {
                    var fuentes = contexto.getEnvironment().getPropertySources();
                    fuentes.remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
                    fuentes.remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
                    fuentes.addLast(propiedades);
                })
                .withPropertyValues("MYHOME_MAILJET_API_KEY=" + CLAVE_API, "MYHOME_MAILJET_SECRET_KEY=" + CLAVE_SECRETA,
                        "MYHOME_CORREO_URL_PUBLICA=" + ORIGEN_LOCAL, "MYHOME_CORREO_CAPTURA_URL=")
                .run(contexto -> {
                    var correo = contexto.getBean(CorreoTransaccional.class);
                    assertThat(correo.disponible()).isTrue();
                    assertThat(correo.preparar(DESTINATARIO_FICTICIO, CONTENIDO, "aviso-1").remitente())
                            .isEqualTo("My Home <myhomeavisos@gmail.com>");
                });
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://127.0.0.1:8080", "http://localhost:8080", "https://myhome.example.invalid"})
    void usaElOrigenDeMyHomeYEnviaTextoYHtmlPorHttps(String origen) {
        var constructor = RestClient.builder();
        var receptor = MockRestServiceServer.bindTo(constructor).build();
        String credenciales = Base64.getEncoder().encodeToString((CLAVE_API + ":" + CLAVE_SECRETA)
                .getBytes(StandardCharsets.UTF_8));
        receptor.expect(requestTo(API_MAILJET))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Basic " + credenciales))
                .andExpect(jsonPath("$.Messages[0].From.Email").value(REMITENTE_FICTICIO))
                .andExpect(jsonPath("$.Messages[0].From.Name").value("My Home"))
                .andExpect(jsonPath("$.Messages[0].To[0].Email").value(DESTINATARIO_FICTICIO))
                .andExpect(jsonPath("$.Messages[0].Subject").value(CONTENIDO.asunto()))
                .andExpect(jsonPath("$.Messages[0].TextPart").value(CONTENIDO.texto()))
                .andExpect(jsonPath("$.Messages[0].HTMLPart").value(CONTENIDO.html()))
                .andExpect(jsonPath("$.Messages[0].CustomID").value("aviso-1"))
                .andExpect(jsonPath("$.Messages[0].TrackOpens").value("disabled"))
                .andExpect(jsonPath("$.Messages[0].TrackClicks").value("disabled"))
                .andRespond(aceptacionMailjet());

        var correo = new CorreoTransaccional(CLAVE_API, CLAVE_SECRETA, REMITENTE_FICTICIO, origen, "", constructor.build());

        assertThat(correo.disponible()).isTrue();
        assertThat(correo.enlace(RUTA_AVISO)).isEqualTo(origen + RUTA_AVISO);
        assertThat(correo.enviar(correo.preparar(DESTINATARIO_FICTICIO, CONTENIDO, "aviso-1"))).isEqualTo(Resultado.ENVIADO);
        receptor.verify();
    }

    @Test
    void reintentaAvisosAnterioresDesdeElRemitenteActualConElMismoIdentificador() {
        var constructor = RestClient.builder();
        var receptor = MockRestServiceServer.bindTo(constructor).build();
        var intentos = new AtomicInteger();
        receptor.expect(ExpectedCount.twice(), requestTo(API_MAILJET))
                .andExpect(jsonPath("$.Messages[0].From.Email").value(REMITENTE_FICTICIO))
                .andExpect(jsonPath("$.Messages[0].CustomID").value("aviso/anterior"))
                .andExpect(jsonPath("$.Messages[0].TextPart").value(CONTENIDO.texto()))
                .andExpect(jsonPath("$.Messages[0].HTMLPart").doesNotHaveJsonPath())
                .andRespond(solicitud -> (intentos.incrementAndGet() == 1
                        ? withStatus(HttpStatus.SERVICE_UNAVAILABLE) : aceptacionMailjet()).createResponse(solicitud));
        var correo = correo(constructor.build());
        var anterior = new Envio("Anterior <anterior@example.invalid>", DESTINATARIO_FICTICIO,
                new Contenido(CONTENIDO.asunto(), CONTENIDO.texto(), null), "aviso/anterior");

        assertThat(correo.enviar(anterior)).isEqualTo(Resultado.REINTENTAR);
        assertThat(correo.enviar(anterior)).isEqualTo(Resultado.ENVIADO);
        receptor.verify();
    }

    @ParameterizedTest
    @CsvSource({"400, RECHAZADO", "401, REINTENTAR", "403, REINTENTAR", "408, REINTENTAR",
        "409, REINTENTAR", "429, REINTENTAR", "503, REINTENTAR"})
    void clasificaLasRespuestasHttpDeMailjet(int codigo, Resultado resultado) {
        assertThat(enviarConRespuesta(withStatus(HttpStatusCode.valueOf(codigo)))).isEqualTo(resultado);
    }

    @ParameterizedTest
    @CsvSource({"400, RECHAZADO", "429, REINTENTAR", "503, REINTENTAR"})
    void interpretaErroresDelMensajeAunqueLaSolicitudHttpSeaExitosa(int codigo, Resultado resultado) {
        String respuesta = """
                {"Messages":[{"Status":"error","Errors":[{"StatusCode":%d}]}]}
                """.formatted(codigo);
        assertThat(enviarConRespuesta(withSuccess(respuesta, MediaType.APPLICATION_JSON))).isEqualTo(resultado);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"Messages\":[{\"Status\":\"success\",\"To\":[{}]}]}", "{\"Messages\":[]}", "json inválido"})
    void reintentaSiLaRespuestaNoConfirmaLaAceptacion(String respuesta) {
        assertThat(enviarConRespuesta(withSuccess(respuesta, MediaType.APPLICATION_JSON))).isEqualTo(Resultado.REINTENTAR);
    }

    @Test
    void permiteReintentarSiLaConexionInterrumpeElEnvio() {
        assertThat(enviarConRespuesta(solicitud -> { throw new IOException("Conexión ficticia interrumpida."); }))
                .isEqualTo(Resultado.REINTENTAR);
    }

    @ParameterizedTest
    @CsvSource({"'', clave", "clave, ''", "' ', ' '"})
    void mantieneElCorreoDesactivadoSiFaltaUnaClave(String claveApi, String claveSecreta) {
        var correo = new CorreoTransaccional(claveApi, claveSecreta, REMITENTE_FICTICIO, ORIGEN_LOCAL, "", clienteSinRed());

        assertThat(correo.disponible()).isFalse();
        assertThat(correo.enviar(correo.preparar(DESTINATARIO_FICTICIO, CONTENIDO, "aviso-2"))).isEqualTo(Resultado.REINTENTAR);
    }

    @ParameterizedTest
    @ValueSource(strings = {"destino-incompleto", "Grupo:destino@example.invalid;", "Uno <destino@example.invalid>",
        "destino@example.invalid,otro"})
    void rechazaDestinatariosQueNoSonDireccionesSimples(String destino) {
        var correo = correo(clienteSinRed());

        assertThat(correo.enviar(correo.preparar(destino, CONTENIDO, "aviso-2"))).isEqualTo(Resultado.RECHAZADO);
    }

    @Test
    void rechazaIdentificadoresQueExcedenElLimiteDeMailjet() {
        var correo = correo(clienteSinRed());

        assertThat(correo.enviar(correo.preparar(DESTINATARIO_FICTICIO, CONTENIDO, "a".repeat(65))))
                .isEqualTo(Resultado.RECHAZADO);
    }

    @Test
    void daPrioridadALaCapturaLocalSinCompartirClavesDeMailjet() {
        var constructor = RestClient.builder();
        var receptor = MockRestServiceServer.bindTo(constructor).build();
        receptor.expect(requestTo("http://127.0.0.1:9011/emails"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(headerDoesNotExist(HttpHeaders.AUTHORIZATION))
                .andExpect(header("Idempotency-Key", "aviso-capturado"))
                .andExpect(jsonPath("$.from").value("My Home <captura@example.invalid>"))
                .andExpect(jsonPath("$.html").exists())
                .andRespond(withSuccess("{\"id\":\"envio-capturado\"}", MediaType.APPLICATION_JSON));

        var correo = new CorreoTransaccional(CLAVE_API, CLAVE_SECRETA, REMITENTE_FICTICIO,
                ORIGEN_LOCAL, "http://127.0.0.1:9011", constructor.build());
        var contenido = new PlantillasCorreo("").crear("Prueba local", List.of("Mensaje ficticio"), null);

        assertThat(correo.enviar(correo.preparar(DESTINATARIO_FICTICIO, contenido, "aviso-capturado")))
                .isEqualTo(Resultado.ENVIADO);
        receptor.verify();
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://myhome.example.invalid", "http://127.0.0.1:8080/notificaciones",
        "http://localhost:65536", "https://myhome.example.invalid?dato=valor-ficticio"})
    void indicaLaVariableQueDebeCorregirseParaLosEnlaces(String origen) {
        var cliente = clienteSinRed();
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new CorreoTransaccional("", "", "", origen, "", cliente))
                .withMessageContaining("MYHOME_CORREO_URL_PUBLICA")
                .withMessageNotContaining(origen);
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://captura.example.invalid", "http://localhost:9011", "http://127.0.0.1:9011/emails"})
    void indicaLaVariableQueDebeCorregirseSiLaCapturaNoEsLocal(String captura) {
        var cliente = clienteSinRed();
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new CorreoTransaccional("", "", "", ORIGEN_LOCAL, captura, cliente))
                .withMessageContaining("MYHOME_CORREO_CAPTURA_URL")
                .withMessageNotContaining(captura);
    }

    private static Resultado enviarConRespuesta(ResponseCreator respuesta) {
        var constructor = RestClient.builder();
        var receptor = MockRestServiceServer.bindTo(constructor).build();
        receptor.expect(requestTo(API_MAILJET)).andRespond(respuesta);
        var correo = correo(constructor.build());

        Resultado resultado = correo.enviar(correo.preparar(DESTINATARIO_FICTICIO, CONTENIDO, "aviso-2"));
        receptor.verify();
        return resultado;
    }

    private static ResponseCreator aceptacionMailjet() {
        return withStatus(HttpStatus.CREATED).contentType(MediaType.APPLICATION_JSON)
                .body("{\"Messages\":[{\"Status\":\"success\",\"To\":[{\"MessageID\":1234567890}]}]}");
    }

    private static CorreoTransaccional correo(RestClient cliente) {
        return new CorreoTransaccional(CLAVE_API, CLAVE_SECRETA, REMITENTE_FICTICIO, ORIGEN_LOCAL, "", cliente);
    }

    private static RestClient clienteSinRed() {
        var constructor = RestClient.builder();
        MockRestServiceServer.bindTo(constructor).build();
        return constructor.build();
    }
}
