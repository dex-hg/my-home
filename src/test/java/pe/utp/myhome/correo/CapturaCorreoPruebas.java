package pe.utp.myhome.correo;

import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.mock.http.client.MockClientHttpResponse;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;
import static org.assertj.core.api.Assertions.assertThat;

@TestConfiguration(proxyBeanMethods = false)
public class CapturaCorreoPruebas {
    @Bean
    BuzonPruebas buzonPruebas() { return new BuzonPruebas(); }

    @Bean @Primary
    @Qualifier("relojCorreo")
    RelojPruebas relojPruebas() { return new RelojPruebas(); }

    @Bean @Primary
    CorreoTransaccional correoCapturado(BuzonPruebas buzon) {
        return new CorreoTransaccional("", "My Home <captura@example.invalid>", "http://127.0.0.1:9010",
                "http://127.0.0.1:9011", RestClient.builder().requestFactory((uri, metodo) -> new MockClientHttpRequest(metodo, uri) {
                    @Override
                    protected org.springframework.http.client.ClientHttpResponse executeInternal() {
                        assertThat(uri).isEqualTo(URI.create("http://127.0.0.1:9011/emails"));
                        assertThat(getHeaders().getFirst("Authorization")).isNull();
                        var datos = JsonMapper.shared().readTree(getBodyAsBytes());
                        var mensaje = new Mensaje(datos.path("from").stringValue(), datos.path("to").get(0).stringValue(),
                                datos.path("subject").stringValue(), datos.path("text").stringValue(),
                                datos.path("html").stringValue(null), getHeaders().getFirst("Idempotency-Key"));
                        return buzon.recibir(mensaje);
                    }
                }).build());
    }

    public record Mensaje(String remitente, String destinatario, String asunto, String texto, String html, String clave) {
        private static final Pattern CODIGO = Pattern.compile("(?m)^([0-9]{6})$");
        public String codigo() {
            var encontrado = CODIGO.matcher(texto);
            if (!encontrado.find()) { throw new IllegalStateException("El mensaje no contiene un código."); }
            return encontrado.group(1);
        }
        @Override public String toString() { return "Mensaje[contenido protegido]"; }
    }

    public static class BuzonPruebas {
        private final List<Mensaje> recibidos = new ArrayList<>();
        private HttpStatus siguiente = HttpStatus.OK;

        synchronized MockClientHttpResponse recibir(Mensaje mensaje) {
            recibidos.add(mensaje);
            var respuesta = new MockClientHttpResponse("{\"id\":\"capturado\"}".getBytes(java.nio.charset.StandardCharsets.UTF_8), siguiente);
            respuesta.getHeaders().setContentType(MediaType.APPLICATION_JSON);
            siguiente = HttpStatus.OK;
            return respuesta;
        }

        public synchronized void limpiar() { recibidos.clear(); siguiente = HttpStatus.OK; }
        public synchronized List<Mensaje> recibidos() { return List.copyOf(recibidos); }
        public synchronized Mensaje ultimo() { return recibidos.getLast(); }
        public synchronized void responder(HttpStatus estado) { siguiente = estado; }
    }

    public static class RelojPruebas extends Clock {
        private final AtomicReference<Instant> momento = new AtomicReference<>(Instant.now().truncatedTo(ChronoUnit.MICROS));
        public void reiniciar() { momento.set(Instant.now().truncatedTo(ChronoUnit.MICROS)); }
        public void avanzar(Duration duracion) { momento.updateAndGet(instante -> instante.plus(duracion)); }
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zona) { return fixed(instant(), zona); }
        @Override public Instant instant() { return momento.get(); }
    }
}
