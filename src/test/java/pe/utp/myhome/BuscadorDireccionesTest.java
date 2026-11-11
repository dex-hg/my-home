package pe.utp.myhome;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.ubicaciones.BuscadorDirecciones;
import pe.utp.myhome.ubicaciones.TerritorioSjl;
import static org.assertj.core.api.Assertions.*;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class BuscadorDireccionesTest {
    private MockRestServiceServer proveedor;
    private BuscadorDirecciones buscador;
    private static final String RESPUESTA = """
            {"features":[
              {"geometry":{"type":"Point","coordinates":[-76.995,-11.986]},"properties":{"name":"San Carlos","district":"San Juan de Lurigancho"}},
              {"geometry":{"type":"Point","coordinates":[-77.03,-12.12]},"properties":{"name":"Fuera de SJL"}},
              {"geometry":{"type":"Point","coordinates":["inválido",-11.986]},"properties":{}}
            ]}
            """;

    @BeforeEach
    void prepararProveedorSimulado() {
        var constructor = RestClient.builder();
        proveedor = MockRestServiceServer.bindTo(constructor).build();
        buscador = new BuscadorDirecciones(new TerritorioSjl(), "https://direcciones.example.invalid", constructor.build(),
                Clock.fixed(Instant.parse("2026-11-09T12:00:00Z"), ZoneOffset.UTC));
    }

    @Test
    void filtraResultadosFueraDelDistritoYReutilizaLaConsultaSinRepetirLaPeticion() {
        proveedor.expect(requestTo(startsWith("https://direcciones.example.invalid/api/?q=")))
                .andRespond(withSuccess(RESPUESTA, MediaType.APPLICATION_JSON));
        var resultados = buscador.buscar("San Carlos");
        assertThat(resultados).hasSize(1);
        assertThat(resultados.getFirst().latitud()).isEqualTo(-11.986);
        assertThat(buscador.buscar("  san   carlos  ")).isEqualTo(resultados);
        proveedor.verify();
    }

    @Test
    void limitaLasConsultasDiferentesSinLlamarOtraVezAlProveedor() {
        proveedor.expect(requestTo(startsWith("https://direcciones.example.invalid/api/")))
                .andRespond(withSuccess(RESPUESTA, MediaType.APPLICATION_JSON));
        buscador.buscar("San Carlos");
        assertThatThrownBy(() -> buscador.buscar("Campoy"))
                .isInstanceOfSatisfying(ExcepcionOperacion.class, excepcion -> assertThat(excepcion.getEstado()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS));
        proveedor.verify();
    }

    @Test
    void unFalloDelProveedorDevuelveUnaAlternativaSinExponerLaDireccionConsultada() {
        proveedor.expect(requestTo(startsWith("https://direcciones.example.invalid/api/"))).andRespond(withServerError());
        assertThatThrownBy(() -> buscador.buscar("Referencia de prueba reservada"))
                .isInstanceOf(ExcepcionOperacion.class).hasMessageContaining("coordenadas")
                .hasMessageNotContaining("Referencia de prueba reservada");
        proveedor.verify();
    }

    @Test
    void rechazaConsultasVaciasYCortasAntesDeAccederAlProveedor() {
        for (String consulta : new String[]{"", "a", "x".repeat(161)}) {
            assertThatThrownBy(() -> buscador.buscar(consulta)).isInstanceOf(ExcepcionOperacion.class);
        }
        proveedor.verify();
    }
}
