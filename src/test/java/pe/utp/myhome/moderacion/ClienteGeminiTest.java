package pe.utp.myhome.moderacion;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ClienteGeminiTest {
    @Test
    void reconoceElModoConUnEspacioInvisibleCopiado() {
        var cliente = new ClienteGemini("\u200Bautomatico", "", "gemini-3.5-flash-lite", "");

        assertThat(cliente.modo()).isEqualTo(ClienteGemini.Modo.AUTOMATICO);
    }

    @Test
    void indicaQuePropiedadCorregirCuandoElModoEsInvalido() {
        assertThatThrownBy(() -> new ClienteGemini("desarrollo", "", "gemini-3.5-flash-lite", ""))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("myhome.gemini.modo debe ser mesa, asistido o automatico.");
    }
}
