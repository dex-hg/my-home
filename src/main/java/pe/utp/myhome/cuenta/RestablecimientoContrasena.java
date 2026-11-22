package pe.utp.myhome.cuenta;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;

@Entity
@Table(name = "restablecimientos_contrasena")
class RestablecimientoContrasena {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idRestablecimiento;
    @Column(nullable = false, unique = true)
    private Long idUsuario;
    @Column(nullable = false, length = 64, unique = true)
    private String huella;
    @Column(nullable = false, length = 120)
    private String correo;
    @Column(nullable = false)
    private long versionAcceso;
    @Column(nullable = false)
    private OffsetDateTime venceEn;
    private OffsetDateTime usadoEn;

    protected RestablecimientoContrasena() { }

    RestablecimientoContrasena(Usuario cuenta, String huella, OffsetDateTime venceEn) {
        idUsuario = cuenta.getIdUsuario();
        correo = cuenta.getCorreo();
        versionAcceso = cuenta.getVersionAcceso();
        this.huella = huella;
        this.venceEn = venceEn;
    }

    boolean vigentePara(Usuario cuenta, OffsetDateTime ahora) {
        return usadoEn == null && venceEn.isAfter(ahora) && idUsuario.equals(cuenta.getIdUsuario())
                && versionAcceso == cuenta.getVersionAcceso() && correo.equals(cuenta.getCorreo())
                && cuenta.isCorreoVerificado() && cuenta.accesoDisponible(ahora);
    }

    Long identificador() { return idRestablecimiento; }
    Long cuenta() { return idUsuario; }
    void usar(OffsetDateTime ahora) { usadoEn = ahora; }
}
