package pe.utp.myhome.inmuebles;

import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.math.BigDecimal;
import pe.utp.myhome.compartido.ExcepcionOperacion;

@Embeddable
public record ServicioVivienda(@Enumerated(EnumType.STRING) Cobro cobro, BigDecimal importe) {
    public enum Cobro {
        INCLUIDO("Incluido en la renta"), CONSUMO("Según consumo"), FIJO("Cargo fijo mensual"), NO_APLICA("No aplica");

        private final String etiqueta;
        Cobro(String etiqueta) { this.etiqueta = etiqueta; }
        public String getEtiqueta() { return etiqueta; }
    }

    static ServicioVivienda validar(String modo, BigDecimal importe, String nombre) {
        Cobro cobro = null;
        if (modo != null && !modo.isBlank()) {
            try { cobro = Cobro.valueOf(modo); }
            catch (IllegalArgumentException excepcion) { throw ExcepcionOperacion.datosInvalidos("Selecciona cómo se cobra " + nombre + "."); }
        }
        if (cobro == Cobro.FIJO) { return new ServicioVivienda(cobro, ImportesVivienda.validar(importe, false, nombre)); }
        if (importe != null) {
            throw ExcepcionOperacion.datosInvalidos("Declara un importe de " + nombre + " solo si se cobra un cargo fijo mensual.");
        }
        return cobro == null ? null : new ServicioVivienda(cobro, null);
    }

    BigDecimal importeFijo() { return cobro == Cobro.FIJO ? importe : BigDecimal.ZERO; }
}
