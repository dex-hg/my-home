package pe.utp.myhome.cuenta;

import jakarta.persistence.*;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

@Entity
@Table(name = "vetos_cuenta")
public class VetoCuenta {
    public static final ZoneId ZONA_LIMA = ZoneId.of("America/Lima");
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/uuuu 'a las' HH:mm");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idVeto;
    @Column(nullable = false)
    private Long idCuenta;
    @Column(nullable = false)
    private Long idResponsable;
    @Column(nullable = false, length = 350)
    private String motivo;
    @Column(nullable = false)
    private OffsetDateTime aplicadoEn;
    @Column(nullable = false)
    private OffsetDateTime venceEn;
    private OffsetDateTime levantadoEn;
    private Long idLevanto;

    protected VetoCuenta() { }

    VetoCuenta(Long idCuenta, Long idResponsable, String motivo, OffsetDateTime aplicadoEn, OffsetDateTime venceEn) {
        this.idCuenta = idCuenta;
        this.idResponsable = idResponsable;
        this.motivo = motivo;
        this.aplicadoEn = aplicadoEn;
        this.venceEn = venceEn;
    }

    void levantar(Long responsable, OffsetDateTime ahora) {
        idLevanto = responsable;
        levantadoEn = ahora;
    }

    String mensaje() {
        return "Tu cuenta tiene un veto hasta el " + getVencimientoVisible() + " (hora de Lima). Motivo: " + motivo;
    }

    public Long getIdVeto() { return idVeto; }
    public Long getIdResponsable() { return idResponsable; }
    public String getMotivo() { return motivo; }
    public Long getIdLevanto() { return idLevanto; }
    public String getInicioVisible() { return fechaVisible(aplicadoEn); }
    public String getVencimientoVisible() { return fechaVisible(venceEn); }
    public String getLevantamientoVisible() { return levantadoEn == null ? null : fechaVisible(levantadoEn); }

    public String estado(OffsetDateTime ahora) {
        if (levantadoEn != null) { return "Levantado"; }
        return venceEn.isAfter(ahora) ? "Vigente" : "Vencido";
    }

    static String fechaVisible(OffsetDateTime fecha) { return FECHA.format(fecha.atZoneSameInstant(ZONA_LIMA)); }
}
