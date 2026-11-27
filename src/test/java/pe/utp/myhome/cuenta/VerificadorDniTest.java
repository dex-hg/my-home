package pe.utp.myhome.cuenta;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

class VerificadorDniTest {
    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"  "})
    void sinClaveRechazaLaConsultaAntesDeContactarAlProveedor(String clave) {
        var constructor = RestClient.builder();
        var servidor = MockRestServiceServer.bindTo(constructor).build();
        var verificador = new VerificadorDni(clave, constructor.build());

        assertThatExceptionOfType(ExcepcionOperacion.class)
                .isThrownBy(() -> verificador.consultarNombre("81111111"))
                .withMessage("No pudimos verificar tu DNI en este momento. Intenta más tarde.")
                .satisfies(excepcion -> assertThat(excepcion.getEstado()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
        servidor.verify();
    }

    @Test
    void errorAlConstruirLaPeticionOcultaElDetallePrivado() {
        var cliente = RestClient.builder().requestFactory((direccion, metodo) -> {
            throw new IllegalArgumentException("Detalle privado de la cabecera.");
        }).build();
        var verificador = new VerificadorDni("clave-ficticia", cliente);

        assertThatExceptionOfType(ExcepcionOperacion.class)
                .isThrownBy(() -> verificador.consultarNombre("81111111"))
                .withMessage("No pudimos verificar tu DNI en este momento. Intenta más tarde.")
                .withNoCause();
    }
}
