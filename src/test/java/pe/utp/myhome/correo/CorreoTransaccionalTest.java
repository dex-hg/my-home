package pe.utp.myhome.correo;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.headerDoesNotExist;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class CorreoTransaccionalTest {
    private static final String CLAVE_FICTICIA = "clave-de-pruebas";
    private static final String REMITENTE_FICTICIO = "My Home <avisos@example.invalid>";
    private static final String DESTINATARIO_FICTICIO = "destino@example.invalid";
    private static final String RUTA_AVISO = "/notificaciones/enlace?id=1";

    @ParameterizedTest
    @ValueSource(strings = {"http://127.0.0.1:8080", "http://localhost:8080", "https://myhome.example.invalid"})
    void usaElOrigenDeMyHomeEnLosEnlacesYEnviaPorResend(String origen) {
        var constructor = RestClient.builder();
        var proveedor = MockRestServiceServer.bindTo(constructor).build();
        proveedor.expect(requestTo("https://api.resend.com/emails"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer " + CLAVE_FICTICIA))
                .andExpect(header("Idempotency-Key", "aviso-1"))
                .andExpect(jsonPath("$.from").value(REMITENTE_FICTICIO))
                .andExpect(jsonPath("$.to[0]").value(DESTINATARIO_FICTICIO))
                .andExpect(jsonPath("$.subject").value("Avance de la visita"))
                .andExpect(jsonPath("$.html").value("<p>Mensaje ficticio</p>"))
                .andExpect(jsonPath("$.text").value("Mensaje ficticio"))
                .andRespond(withSuccess("{\"id\":\"envio-prueba\"}", MediaType.APPLICATION_JSON));

        var correo = new CorreoTransaccional(CLAVE_FICTICIA, "avisos@example.invalid", origen, "", constructor.build());

        assertThat(correo.disponible()).isTrue();
        assertThat(correo.enlace(RUTA_AVISO)).isEqualTo(origen + RUTA_AVISO);
        assertThat(correo.enviar(correo.preparar(DESTINATARIO_FICTICIO,
                new CorreoTransaccional.Contenido("Avance de la visita", "Mensaje ficticio", "<p>Mensaje ficticio</p>"), "aviso-1")))
                .isEqualTo(CorreoTransaccional.Resultado.ENVIADO);
        proveedor.verify();
    }

    @Test
    void enviaALaCapturaLocalSinCompartirLaClaveDeResend() {
        var constructor = RestClient.builder();
        var receptor = MockRestServiceServer.bindTo(constructor).build();
        receptor.expect(requestTo("http://127.0.0.1:9011/emails"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(headerDoesNotExist("Authorization"))
                .andExpect(jsonPath("$.html").exists())
                .andRespond(withSuccess("{\"id\":\"envio-capturado\"}", MediaType.APPLICATION_JSON));

        var correo = new CorreoTransaccional(CLAVE_FICTICIA, REMITENTE_FICTICIO, "http://localhost:8080",
                "http://127.0.0.1:9011", constructor.build());

        var contenido = new PlantillasCorreo("").crear("Prueba local", List.of("Mensaje ficticio"), null);
        assertThat(correo.enviar(correo.preparar(DESTINATARIO_FICTICIO, contenido, "aviso-capturado")))
                .isEqualTo(CorreoTransaccional.Resultado.ENVIADO);
        receptor.verify();
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://myhome.example.invalid", "http://127.0.0.1:8080/notificaciones",
        "http://localhost:65536", "https://myhome.example.invalid?dato=valor-ficticio"})
    void indicaLaVariableQueDebeCorregirseParaLosEnlaces(String origen) {
        var cliente = clienteSinRed();
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new CorreoTransaccional(CLAVE_FICTICIA, REMITENTE_FICTICIO, origen, "", cliente))
                .withMessageContaining("MYHOME_CORREO_URL_PUBLICA")
                .withMessageNotContaining(origen);
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://captura.example.invalid", "http://localhost:9011", "http://127.0.0.1:9011/emails"})
    void indicaLaVariableQueDebeCorregirseSiLaCapturaNoEsLocal(String captura) {
        var cliente = clienteSinRed();
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new CorreoTransaccional(CLAVE_FICTICIA, REMITENTE_FICTICIO,
                        "http://127.0.0.1:8080", captura, cliente))
                .withMessageContaining("MYHOME_CORREO_CAPTURA_URL")
                .withMessageNotContaining(captura);
    }

    private RestClient clienteSinRed() {
        var constructor = RestClient.builder();
        MockRestServiceServer.bindTo(constructor).build();
        return constructor.build();
    }
}
