package pe.utp.myhome.archivos;

import jakarta.persistence.*;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import pe.utp.myhome.moderacion.AnalizadorFotos.Categoria;
import pe.utp.myhome.moderacion.AnalizadorFotos.Resultado;

@Entity
@Table(name = "revisiones_foto")
public class RevisionFoto {
    enum Estado { PENDIENTE, MESA, ACEPTADA, RECHAZADA, SUPERADA }
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/uuuu HH:mm")
            .withZone(ZoneId.of("America/Lima"));

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idRevision;
    private Long idLote;
    private Long idFoto;
    @Column(length = 140, nullable = false)
    private String nombre;
    @Enumerated(EnumType.STRING)
    @Column(length = 12, nullable = false)
    private Estado estado;
    @Enumerated(EnumType.STRING)
    @Column(length = 16)
    private Categoria categoria;
    @Column(length = 300)
    private String motivo;
    @Column(length = 90)
    private String versionAnalisis;
    private OffsetDateTime analizadaEn;
    private OffsetDateTime proximoIntento;
    private int intentos;
    private Long idRevisor;
    @Column(length = 300)
    private String motivoMesa;
    private OffsetDateTime decididaEn;

    protected RevisionFoto() { }

    RevisionFoto(Long lote, Long foto, String nombre, boolean mesa, OffsetDateTime ahora) {
        idLote = lote;
        idFoto = foto;
        this.nombre = nombre;
        estado = mesa ? Estado.MESA : Estado.PENDIENTE;
        proximoIntento = ahora;
    }

    Long lote() { return idLote; }
    Estado estado() { return estado; }
    int intentos() { return intentos; }
    boolean abierta() { return estado == Estado.PENDIENTE || estado == Estado.MESA; }
    void superar() { estado = Estado.SUPERADA; }
    void tomar(OffsetDateTime ahora) {
        intentos++;
        proximoIntento = ahora.plusMinutes(2);
    }

    void analizar(Resultado resultado, boolean aplicar, OffsetDateTime ahora) {
        categoria = resultado.categoria();
        motivo = resultado.motivo();
        versionAnalisis = resultado.version();
        analizadaEn = ahora;
        if (!aplicar || !resultado.concluyente() || categoria == Categoria.DUDOSA) {
            estado = Estado.MESA;
            return;
        }
        estado = categoria == Categoria.PERMITIDA ? Estado.ACEPTADA : Estado.RECHAZADA;
    }

    void decidir(boolean aceptar, Long revisor, String motivo, OffsetDateTime ahora) {
        idRevisor = revisor;
        motivoMesa = motivo;
        decididaEn = ahora;
        estado = aceptar ? Estado.ACEPTADA : Estado.RECHAZADA;
    }

    public Long getIdRevision() { return idRevision; }
    public Long getIdFoto() { return idFoto; }
    public String getNombre() { return nombre; }
    public boolean isEnMesa() { return estado == Estado.MESA; }
    public String getCategoria() { return categoria == null ? null : categoria.name(); }
    public String getMotivo() { return motivo; }
    public String getMotivoMesa() { return motivoMesa; }
    public String getVersionAnalisis() { return versionAnalisis; }
    public String getFechaAnalisis() { return analizadaEn == null ? null : FECHA.format(analizadaEn); }
    public String getFechaDecision() { return decididaEn == null ? null : FECHA.format(decididaEn); }
    public String getEstadoVisible() {
        return switch (estado) {
            case PENDIENTE -> "Pendiente de análisis";
            case MESA -> "Pendiente de revisión por la Mesa";
            case ACEPTADA -> "Admitida";
            case RECHAZADA -> "Rechazada";
            case SUPERADA -> "Sustituida por una edición posterior";
        };
    }
}
