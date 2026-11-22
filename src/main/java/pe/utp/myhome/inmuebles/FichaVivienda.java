package pe.utp.myhome.inmuebles;

import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Embedded;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Embeddable
public record FichaVivienda(
        @Enumerated(EnumType.STRING) @Column(length = 16) TipoVivienda tipoVivienda,
        Integer banos,
        @Enumerated(EnumType.STRING) @Column(length = 12) BanoCuarto banoCuarto,
        @Column(length = 220) String espaciosCompartidos,
        @Column(precision = 10, scale = 2) BigDecimal mantenimientoSoles,
        @Column(precision = 10, scale = 2) BigDecimal adelantoSoles,
        LocalDate fechaDisponible,
        @Embedded
        @AttributeOverride(name = "cobro", column = @Column(name = "agua_cobro", length = 16))
        @AttributeOverride(name = "importe", column = @Column(name = "agua_importe", precision = 10, scale = 2))
        ServicioVivienda agua,
        @Embedded
        @AttributeOverride(name = "cobro", column = @Column(name = "luz_cobro", length = 16))
        @AttributeOverride(name = "importe", column = @Column(name = "luz_importe", precision = 10, scale = 2))
        ServicioVivienda luz,
        @Embedded
        @AttributeOverride(name = "cobro", column = @Column(name = "internet_cobro", length = 16))
        @AttributeOverride(name = "importe", column = @Column(name = "internet_importe", precision = 10, scale = 2))
        ServicioVivienda internet,
        @Embedded
        @AttributeOverride(name = "cobro", column = @Column(name = "gas_cobro", length = 16))
        @AttributeOverride(name = "importe", column = @Column(name = "gas_importe", precision = 10, scale = 2))
        ServicioVivienda gas) {
    static final FichaVivienda VACIA = new FichaVivienda(null, null, null, null, null, null, null, null, null, null, null);

    public enum BanoCuarto {
        PRIVADO("Privado"), COMPARTIDO("Compartido");

        private final String etiqueta;
        BanoCuarto(String etiqueta) { this.etiqueta = etiqueta; }
        public String getEtiqueta() { return etiqueta; }
    }

    public record ServicioDeclarado(String nombre, ServicioVivienda servicio) { }

    public List<ServicioDeclarado> servicios() {
        return List.of(new ServicioDeclarado("Agua", agua), new ServicioDeclarado("Luz", luz),
                new ServicioDeclarado("Internet", internet), new ServicioDeclarado("Gas", gas));
    }
}
