package pe.utp.myhome.notificaciones;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

@Entity
@Table(name = "notificaciones", uniqueConstraints = @UniqueConstraint(name = "uq_myhome_notificacion_evento",
        columnNames = {"id_destinatario", "tipo", "id_referencia"}))
public class Notificacion {
    private static final DateTimeFormatter FECHA = DateTimeFormatter
            .ofPattern("d 'de' MMMM 'de' uuuu, HH:mm", Locale.forLanguageTag("es-PE"))
            .withZone(ZoneId.of("America/Lima"));

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idNotificacion;
    @Column(name = "id_destinatario", nullable = false)
    private Long idDestinatario;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private TipoNotificacion tipo;
    @Column(name = "id_referencia", nullable = false)
    private Long idReferencia;
    private Long idInmueble;
    @Column(nullable = false, length = 500)
    private String contenido;
    @Column(nullable = false)
    private OffsetDateTime fechaCreacion;
    private OffsetDateTime fechaLectura;

    protected Notificacion() { }

    Notificacion(Long destinatario, TipoNotificacion tipo, Long referencia, Long inmueble, String contenido, OffsetDateTime fecha) {
        idDestinatario = destinatario;
        this.tipo = tipo;
        idReferencia = referencia;
        idInmueble = inmueble;
        this.contenido = contenido;
        fechaCreacion = fecha;
    }

    public Long getIdNotificacion() { return idNotificacion; }
    public Long getIdDestinatario() { return idDestinatario; }
    public TipoNotificacion getTipo() { return tipo; }
    public Long getIdReferencia() { return idReferencia; }
    public Long getIdInmueble() { return idInmueble; }
    public String getContenido() { return contenido; }
    public OffsetDateTime getFechaCreacion() { return fechaCreacion; }
    public OffsetDateTime getFechaLectura() { return fechaLectura; }
    public boolean isLeida() { return fechaLectura != null; }
    public String getFechaVisible() { return FECHA.format(fechaCreacion); }
    public String getTitulo() { return tipo.titulo(); }
    public String getTextoAccion() { return tipo.textoAccion(); }
    public String getDestino() { return tipo.destino(idReferencia, idInmueble); }
}
