package pe.utp.myhome.mensajes;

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
import pe.utp.myhome.compartido.ExcepcionOperacion;

@Entity
@Table(name = "reportes_chat", uniqueConstraints = @UniqueConstraint(
        name = "uq_myhome_reporte_mensaje", columnNames = "id_mensaje"))
public class ReporteMensaje {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idReporte;
    @Column(nullable = false)
    private Long idMensaje;
    @Column(nullable = false)
    private Long idDenunciante;
    @Column(nullable = false, length = MensajeChat.MAXIMO_CARACTERES)
    private String contenidoDenunciado;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Motivo motivo;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Estado estado;
    @Column(nullable = false)
    private OffsetDateTime reportadoEn;
    private OffsetDateTime resueltoEn;
    private Long idModerador;

    protected ReporteMensaje() { }

    ReporteMensaje(MensajeChat mensaje, Long denunciante, Motivo motivo, OffsetDateTime ahora) {
        idMensaje = mensaje.id();
        idDenunciante = denunciante;
        contenidoDenunciado = mensaje.contenido();
        this.motivo = motivo;
        estado = Estado.PENDIENTE;
        reportadoEn = ahora;
    }

    Long id() { return idReporte; }
    Long mensaje() { return idMensaje; }
    Estado estado() { return estado; }

    void resolver(Estado decision, Long moderador, OffsetDateTime ahora) {
        estado = decision;
        idModerador = moderador;
        resueltoEn = ahora.isBefore(reportadoEn) ? reportadoEn : ahora;
    }

    public enum Motivo {
        INSULTO("Insultos o lenguaje ofensivo"),
        ODIO("Discriminación o discurso de odio"),
        ACOSO("Acoso o amenaza"),
        SPAM("Spam o posible estafa"),
        OTRO("Otro motivo");

        private final String etiqueta;
        Motivo(String etiqueta) { this.etiqueta = etiqueta; }
        public String getEtiqueta() { return etiqueta; }

        static Motivo leer(String valor) {
            if (valor != null) {
                for (Motivo motivo : values()) {
                    if (motivo.name().equals(valor)) { return motivo; }
                }
            }
            throw ExcepcionOperacion.datosInvalidos("Selecciona un motivo para el reporte.");
        }
    }

    public enum Estado {
        PENDIENTE("En revisión"),
        RETIRADO("Mensaje retirado"),
        DESESTIMADO("Reporte desestimado");

        private final String etiqueta;
        Estado(String etiqueta) { this.etiqueta = etiqueta; }
        public String getEtiqueta() { return etiqueta; }
    }
}
