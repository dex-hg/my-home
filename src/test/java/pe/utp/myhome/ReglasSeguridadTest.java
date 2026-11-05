package pe.utp.myhome;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.seguridad.ConfiguracionSeguridad;
import pe.utp.myhome.seguridad.LimiteAcceso;
import pe.utp.myhome.seguridad.ProteccionOrigen;
import static org.assertj.core.api.Assertions.*;

class ReglasSeguridadTest {
    @Test
    void comparacionDeOrigenIncluyeProtocoloYPuerto() {
        var proteccion = new ProteccionOrigen("");
        var solicitud = new MockHttpServletRequest("POST", "/publicar");
        solicitud.setServerName("localhost");
        solicitud.setServerPort(8080);
        solicitud.addHeader("Origin", "http://localhost:8081");
        assertThat(proteccion.mismoOrigen(solicitud)).isFalse();
    }

    @Test
    void cabecerasForwardedNoCambianElOrigenConfiable() {
        var proteccion = new ProteccionOrigen("");
        var solicitud = new MockHttpServletRequest("POST", "/publicar");
        solicitud.addHeader("Origin", "https://atacante.example.invalid");
        solicitud.addHeader("Forwarded", "host=atacante.example.invalid;proto=https");
        solicitud.addHeader("X-Forwarded-Host", "atacante.example.invalid");
        assertThat(proteccion.mismoOrigen(solicitud)).isFalse();
    }

    @Test
    void proxyNecesitaUnOrigenPublicoConfiguradoExplicitamente() {
        var proteccion = new ProteccionOrigen("https://myhome.example.invalid");
        var solicitud = new MockHttpServletRequest("POST", "/publicar");
        solicitud.addHeader("Origin", "https://myhome.example.invalid");
        assertThat(proteccion.mismoOrigen(solicitud)).isTrue();
    }

    @Test
    void datosDeUsuarioEnUnaUriNoBurlanElOrigen() {
        var proteccion = new ProteccionOrigen("");
        var solicitud = new MockHttpServletRequest("POST", "/publicar");
        solicitud.addHeader("Origin", "http://atacante@localhost");
        assertThat(proteccion.mismoOrigen(solicitud)).isFalse();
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
