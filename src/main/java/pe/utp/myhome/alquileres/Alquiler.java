package pe.utp.myhome.alquileres;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import pe.utp.myhome.compartido.ExcepcionOperacion;

@Entity
@Table(name = "alquileres")
public class Alquiler {
    public static final String ACTIVO = "ACTIVO";
    public static final String FINALIZADO = "FINALIZADO";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idAlquiler;
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_propuesta", nullable = false, unique = true, updatable = false)
    private PropuestaAlquiler propuesta;
    @Column(nullable = false, updatable = false)
    private Long idInmueble;
    private LocalDate fechaInicio;
    private LocalDate fechaFin;
    @Column(nullable = false, updatable = false)
    private OffsetDateTime confirmadoEn;
    @Column(nullable = false, length = 16)
    private String estado = ACTIVO;
    private OffsetDateTime finalizadoEn;
    private Long finalizadoPor;
    private OffsetDateTime reabiertoEn;
    private Long reabiertoPor;
    private OffsetDateTime fechasRegistradasEn;
    private Long fechasRegistradasPor;

    protected Alquiler() { }

    Alquiler(PropuestaAlquiler propuesta, OffsetDateTime ahora) {
        this.propuesta = propuesta;
        idInmueble = propuesta.getIdInmueble();
        fechaInicio = propuesta.getFechaInicio();
        fechaFin = propuesta.getFechaFin();
        confirmadoEn = ahora;
    }

    void finalizar(Long propietario, OffsetDateTime ahora) {
        estado = FINALIZADO;
        finalizadoPor = propietario;
        finalizadoEn = ahora;
    }

    void registrarFechas(LocalDate inicio, LocalDate fin, Long propietario, OffsetDateTime ahora) {
        CondicionesAlquiler.validarFechas(inicio, fin);
        if (inicio.equals(fechaInicio) && fin.equals(fechaFin)) { return; }
        if (fechaInicio != null) {
            throw ExcepcionOperacion.conflicto("Las fechas acordadas ya están registradas.");
        }
        fechaInicio = inicio;
        fechaFin = fin;
        fechasRegistradasPor = propietario;
        fechasRegistradasEn = ahora;
    }

    public void registrarReapertura(Long propietario, OffsetDateTime ahora) {
        if (FINALIZADO.equals(estado) && reabiertoEn == null) {
            reabiertoPor = propietario;
            reabiertoEn = ahora;
        }
    }

    public Long getIdAlquiler() { return idAlquiler; }
    public Long getIdInmueble() { return idInmueble; }
    public PropuestaAlquiler getPropuesta() { return propuesta; }
    public LocalDate getFechaInicio() { return fechaInicio; }
    public LocalDate getFechaFin() { return fechaFin; }
    public String getInicioVisible() { return CondicionesAlquiler.formatearDia(fechaInicio); }
    public String getFinVisible() { return CondicionesAlquiler.formatearDia(fechaFin); }
    public OffsetDateTime getConfirmadoEn() { return confirmadoEn; }
    public OffsetDateTime getFinalizadoEn() { return finalizadoEn; }
    public OffsetDateTime getReabiertoEn() { return reabiertoEn; }
    public OffsetDateTime getFechasRegistradasEn() { return fechasRegistradasEn; }
    public boolean isActivo() { return ACTIVO.equals(estado); }
}
