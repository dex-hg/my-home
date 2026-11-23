package pe.utp.myhome;

import org.junit.jupiter.api.Test;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.seguridad.ConfiguracionSeguridad;
import pe.utp.myhome.seguridad.LimiteAcceso;
import pe.utp.myhome.ubicaciones.ConfiguracionMapas;
import static org.assertj.core.api.Assertions.*;

class ReglasSeguridadTest {
    @Test
    void laPoliticaDeImagenesSoloIncluyeLosOrigenesConfiguradosParaBaldosas() {
        var mapas = new ConfiguracionMapas("https://{s}.mapas.example.invalid:8443/{z}/{x}/{y}{r}.png");
        assertThat(mapas.origenesBaldosas()).containsExactly(
                "https://a.mapas.example.invalid:8443", "https://b.mapas.example.invalid:8443",
                "https://c.mapas.example.invalid:8443");
        assertThatThrownBy(() -> new ConfiguracionMapas("https://tiles-{z}.example.invalid/{x}/{y}"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void undecimoIntentoDeAccesoSeLimita() {
        var limite = new LimiteAcceso();
        for (int indice = 0; indice < 10; indice++) { limite.comprobar("127.0.0.1"); }
        assertThatThrownBy(() -> limite.comprobar("127.0.0.1")).isInstanceOf(ExcepcionOperacion.class);
    }

    @Test
    void produccionUtilizaBcryptConCosteDoceYSalAleatoria() {
        var codificador = new ConfiguracionSeguridad().codificadorContrasenas();
        String primera = codificador.encode("Clave-ficticia-de-prueba");
        String segunda = codificador.encode("Clave-ficticia-de-prueba");
        assertThat(primera).startsWith("$2a$12$").isNotEqualTo(segunda);
        assertThat(codificador.matches("Clave-ficticia-de-prueba", primera)).isTrue();
    }
}
