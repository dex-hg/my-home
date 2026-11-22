package pe.utp.myhome.inmuebles;

import java.math.BigDecimal;
import pe.utp.myhome.compartido.ExcepcionOperacion;

final class ImportesVivienda {
    private static final BigDecimal MAXIMO = new BigDecimal("99999999.99");

    private ImportesVivienda() { }

    static BigDecimal validar(BigDecimal valor, boolean admiteCero, String campo) {
        if (valor == null || valor.signum() < 0 || (!admiteCero && valor.signum() == 0) || valor.compareTo(MAXIMO) > 0) {
            throw ExcepcionOperacion.datosInvalidos("Revisa el importe de " + campo + ".");
        }
        if (valor.stripTrailingZeros().scale() > 2) { throw ExcepcionOperacion.datosInvalidos("Usa hasta dos decimales en " + campo + "."); }
        return valor.setScale(2);
    }
}
