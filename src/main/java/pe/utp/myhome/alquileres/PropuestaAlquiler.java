package pe.utp.myhome.alquileres;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import pe.utp.myhome.cuenta.Usuario;
import pe.utp.myhome.inmuebles.Inmueble;

@Entity
@Table(name = "propuestas_alquiler")
public class PropuestaAlquiler {
    public static final String PENDIENTE = "PENDIENTE";
    public static final String ACEPTADA = "ACEPTADA";
    public static final String RECHAZADA = "RECHAZADA";
    public static final String RETIRADA = "RETIRADA";
    private static final DateTimeFormatter FECHA = DateTimeFormatter
            .ofPattern("d 'de' MMMM 'de' uuuu, HH:mm", Locale.forLanguageTag("es-PE"))
            .withZone(ZoneId.of("America/Lima"));

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idPropuesta;
    @Column(nullable = false)
    private Long idInmueble;
    @Column(nullable = false)
    private Long idCita;
    @Column(nullable = false)
    private Long idPropietario;
    @Column(nullable = false)
    private Long idInquilino;
    @Column(nullable = false, length = 160)
    private String tituloInmueble;
    @Column(nullable = false, length = 150)
    private String nombrePropietario;
    @Column(nullable = false, length = 150)
    private String nombreInquilino;
    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal precioMensualSoles;
    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal garantiaSoles;
    @Column(nullable = false, length = 20)
    private String estado = PENDIENTE;
    @Column(nullable = false)
    private OffsetDateTime fechaPropuesta;
    private OffsetDateTime fechaRespuesta;
    private LocalDate fechaInicio;
    private LocalDate fechaFin;
    @Column(length = 1000)
    private String condiciones;
    private Long idVeto;
    @Version
    private Long version;

    protected PropuestaAlquiler() { }

    PropuestaAlquiler(Inmueble inmueble, Long idCita, Usuario propietario, Usuario inquilino, OffsetDateTime fecha,
                      CondicionesAlquiler acuerdo) {
        this.idInmueble = inmueble.getIdInmueble();
        this.idCita = idCita;
        idPropietario = propietario.getIdUsuario();
        idInquilino = inquilino.getIdUsuario();
        tituloInmueble = inmueble.getTitulo();
        nombrePropietario = propietario.getNombreCompleto();
        nombreInquilino = inquilino.getNombreCompleto();
        precioMensualSoles = inmueble.getPrecioMensualSoles();
        garantiaSoles = inmueble.getGarantiaSoles();
        fechaPropuesta = fecha;
        fechaInicio = acuerdo.inicio();
        fechaFin = acuerdo.fin();
        condiciones = acuerdo.detalle();
    }

    void resolver(String nuevoEstado, OffsetDateTime fecha) {
        estado = nuevoEstado;
        fechaRespuesta = fecha;
    }

    void retirarPorVeto(Long veto, OffsetDateTime ahora) {
        resolver(RETIRADA, ahora);
        idVeto = veto;
    }

    public Long getIdPropuesta() { return idPropuesta; }
    public Long getIdInmueble() { return idInmueble; }
    public Long getIdCita() { return idCita; }
    public Long getIdPropietario() { return idPropietario; }
    public Long getIdInquilino() { return idInquilino; }
    public String getTituloInmueble() { return tituloInmueble; }
    public String getNombrePropietario() { return nombrePropietario; }
    public String getNombreInquilino() { return nombreInquilino; }
    public BigDecimal getPrecioMensualSoles() { return precioMensualSoles; }
    public BigDecimal getGarantiaSoles() { return garantiaSoles; }
    public String getEstado() { return estado; }
    public OffsetDateTime getFechaPropuesta() { return fechaPropuesta; }
    public OffsetDateTime getFechaRespuesta() { return fechaRespuesta; }
    public LocalDate getFechaInicio() { return fechaInicio; }
    public LocalDate getFechaFin() { return fechaFin; }
    public String getInicioVisible() { return CondicionesAlquiler.formatearDia(fechaInicio); }
    public String getFinVisible() { return CondicionesAlquiler.formatearDia(fechaFin); }
    public String getCondiciones() { return condiciones; }
    public boolean isPendiente() { return PENDIENTE.equals(estado); }
    public boolean isAceptada() { return ACEPTADA.equals(estado); }
    public String getFechaPropuestaVisible() { return FECHA.format(fechaPropuesta); }
    public String getFechaRespuestaVisible() { return fechaRespuesta == null ? "" : FECHA.format(fechaRespuesta); }

    public String getEstadoVisible() {
        return switch (estado) {
            case PENDIENTE -> "Pendiente de respuesta del inquilino";
            case ACEPTADA -> "Alquiler confirmado por ambas partes";
            case RECHAZADA -> "Rechazada por el inquilino";
            case RETIRADA -> idVeto == null ? "Retirada por el propietario" : "Retirada por veto de cuenta";
            default -> "Estado no disponible";
        };
    }
}
