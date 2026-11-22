package pe.utp.myhome.inmuebles;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import pe.utp.myhome.cuenta.Usuario;

@Entity
@Table(name = "historial_anuncios")
public class EventoAnuncio {
    private static final DateTimeFormatter FECHA = DateTimeFormatter
            .ofPattern("d 'de' MMMM 'de' uuuu, HH:mm", Locale.forLanguageTag("es-PE"))
            .withZone(ZoneId.of("America/Lima"));
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idEvento;
    @Column(nullable = false)
    private Long idInmueble;
    private Long idActor;
    private Long idSustento;
    @Column(length = 150)
    private String nombreActor;
    @Column(nullable = false, length = 20)
    private String accion;
    @Column(length = 500)
    private String observacion;
    private OffsetDateTime fechaEvento;
    private Double latitud;
    private Double longitud;

    protected EventoAnuncio() { }

    EventoAnuncio(Inmueble inmueble, Usuario actor, String accion, String observacion, OffsetDateTime fecha) {
        idInmueble = inmueble.getIdInmueble();
        idSustento = inmueble.getIdSustentoActual();
        idActor = actor.getIdUsuario();
        nombreActor = actor.getNombreCompleto();
        this.accion = accion;
        this.observacion = observacion;
        fechaEvento = fecha;
        if (inmueble.isUbicacionConfirmada()) {
            latitud = inmueble.getLatitud();
            longitud = inmueble.getLongitud();
        }
    }

    public Long getIdEvento() { return idEvento; }
    public Long getIdInmueble() { return idInmueble; }
    public Long getIdSustento() { return idSustento; }
    public Long getIdActor() { return idActor; }
    public String getNombreActor() { return nombreActor == null ? "Responsable no registrado" : nombreActor; }
    public String getAccion() { return accion; }
    public String getObservacion() { return observacion; }
    public OffsetDateTime getFechaEvento() { return fechaEvento; }
    public String getFechaVisible() { return fechaEvento == null ? "Fecha anterior no registrada" : FECHA.format(fechaEvento); }
    public String getTitulo() {
        return switch (accion) {
            case "APROBADO" -> "Anuncio aprobado";
            case "RECHAZADO" -> "Anuncio rechazado";
            case "REENVIADO" -> "Corrección enviada a revisión";
            case "UBICACION" -> "Ubicación enviada a revisión";
            case "ARCHIVOS" -> "Archivos actualizados por el propietario";
            case "FICHA" -> "Datos de la vivienda actualizados";
            case "PAUSA" -> "Anuncio pausado por el propietario";
            case "REACTIVACION" -> "Anuncio reactivado por el propietario";
            case "CONFIRMACION" -> "Disponibilidad confirmada por el propietario";
            default -> "Movimiento del anuncio";
        };
    }
}
