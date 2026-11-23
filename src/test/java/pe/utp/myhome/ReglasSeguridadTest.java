package pe.utp.myhome;

import org.junit.jupiter.api.Test;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.seguridad.ConfiguracionSeguridad;
import pe.utp.myhome.seguridad.LimiteAcceso;
import static org.assertj.core.api.Assertions.*;

class ReglasSeguridadTest {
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
