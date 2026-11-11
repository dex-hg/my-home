package pe.utp.myhome;

import org.junit.jupiter.api.Test;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.ubicaciones.TerritorioSjl;
import static org.assertj.core.api.Assertions.*;

class TerritorioSjlTest {
    private final TerritorioSjl territorio = new TerritorioSjl();

    @Test
    void admitePuntosDeSjlPeroNoDistritosVecinosDentroDelRectanguloGeneral() {
        assertThat(territorio.contiene(-12.0165, -76.969)).isTrue();
        assertThat(territorio.contiene(-11.986, -76.995)).isTrue();
        assertThat(territorio.contiene(-11.9, -77.02)).isFalse();
        assertThat(territorio.contiene(-12.12, -77.03)).isFalse();
    }

    @Test
    void rechazaValoresAusentesNoFinitosFueraDeRangoYSinConfirmacion() {
        assertThat(territorio.contiene(null, -76.995)).isFalse();
        assertThat(territorio.contiene(Double.NaN, -76.995)).isFalse();
        assertThat(territorio.contiene(-11.986, Double.POSITIVE_INFINITY)).isFalse();
        assertThat(territorio.contiene(91.0, -76.995)).isFalse();
        assertThatThrownBy(() -> territorio.validar(-11.986, -76.995, false)).isInstanceOf(ExcepcionOperacion.class);
        assertThatCode(() -> territorio.validar(-11.986, -76.995, true)).doesNotThrowAnyException();
    }
}
