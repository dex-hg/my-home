package pe.utp.myhome.cuenta;

import com.fasterxml.jackson.annotation.JsonIgnore;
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

@Entity
@Table(name = "invitaciones_administrativas")
public class InvitacionAdministrativa {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_invitacion")
    private Long idInvitacion;
    @Column(nullable = false, length = 120)
    private String correo;
    @JsonIgnore
    @Column(name = "hash_token", nullable = false, unique = true, length = 64)
    private String hashToken;
    @Column(name = "id_creador", nullable = false)
    private Long idCreador;
    @Column(name = "creada_en", nullable = false)
    private OffsetDateTime creadaEn;
    @Column(name = "vence_en", nullable = false)
    private OffsetDateTime venceEn;
    @Column(name = "usada_en")
    private OffsetDateTime usadaEn;
    @Column(name = "revocada_en")
    private OffsetDateTime revocadaEn;

    public Long getIdInvitacion() { return idInvitacion; }
    public String getCorreo() { return correo; }
    public void setCorreo(String correo) { this.correo = correo; }
    @JsonIgnore public String getHashToken() { return hashToken; }
    public void setHashToken(String hashToken) { this.hashToken = hashToken; }
    public Long getIdCreador() { return idCreador; }
    public void setIdCreador(Long idCreador) { this.idCreador = idCreador; }
    public OffsetDateTime getCreadaEn() { return creadaEn; }
    public void setCreadaEn(OffsetDateTime creadaEn) { this.creadaEn = creadaEn; }
    public OffsetDateTime getVenceEn() { return venceEn; }
    public String getVencimientoVisible() {
        return DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.forLanguageTag("es-PE"))
                .withZone(ZoneId.of("America/Lima")).format(venceEn);
    }
    public void setVenceEn(OffsetDateTime venceEn) { this.venceEn = venceEn; }
    public OffsetDateTime getUsadaEn() { return usadaEn; }
    public void setUsadaEn(OffsetDateTime usadaEn) { this.usadaEn = usadaEn; }
    public OffsetDateTime getRevocadaEn() { return revocadaEn; }
    public void setRevocadaEn(OffsetDateTime revocadaEn) { this.revocadaEn = revocadaEn; }

    public boolean vigente(OffsetDateTime ahora) {
        return usadaEn == null && revocadaEn == null && venceEn.isAfter(ahora);
    }

    public String estado(OffsetDateTime ahora) {
        if (usadaEn != null) { return "Activada"; }
        if (revocadaEn != null) { return "Revocada"; }
        return venceEn.isAfter(ahora) ? "Pendiente" : "Vencida";
    }
}
