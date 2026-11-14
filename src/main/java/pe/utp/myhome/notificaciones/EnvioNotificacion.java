package pe.utp.myhome.notificaciones;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.UUID;
import pe.utp.myhome.cuenta.Usuario;

@Entity
@Table(name = "envios_notificacion")
class EnvioNotificacion {
    enum Estado { PENDIENTE, ENVIADO, OMITIDO, FALLIDO }
    static final int MAXIMO_INTENTOS = 4;

    @Id
    private Long idNotificacion;
    @Column(nullable = false, unique = true)
    private UUID claveEnvio;
    @Column(length = 120, nullable = false)
    private String destino;
    @Enumerated(EnumType.STRING)
    @Column(length = 16, nullable = false)
    private Estado estado = Estado.PENDIENTE;
    @Column(nullable = false)
    private int intentos;
    @Column(nullable = false)
    private OffsetDateTime siguienteEn;
    @Column(nullable = false)
    private OffsetDateTime venceEn;

    protected EnvioNotificacion() { }

    EnvioNotificacion(Notificacion aviso, Usuario cuenta) {
        idNotificacion = aviso.getIdNotificacion();
        claveEnvio = UUID.randomUUID();
        destino = cuenta.getCorreo();
        siguienteEn = aviso.getFechaCreacion();
        venceEn = siguienteEn.plusHours(12);
    }

    boolean autorizado(Usuario cuenta, TipoNotificacion tipo) {
        return "ACTIVO".equals(cuenta.getEstadoCuenta()) && cuenta.isCorreoVerificado() && destino.equals(cuenta.getCorreo())
                && tipo.categoriaCorreo().habilitada(cuenta);
    }

    boolean vencio(OffsetDateTime ahora) { return !venceEn.isAfter(ahora); }
    boolean alcanzoLimite() { return intentos >= MAXIMO_INTENTOS; }
    void tomar(OffsetDateTime ahora) {
        intentos++;
        siguienteEn = ahora.plusMinutes(2);
    }

    void reintentar(OffsetDateTime ahora) { siguienteEn = ahora.plusSeconds(30L << (intentos - 1)); }
    void resolver(Estado estado) { this.estado = estado; }
    Long id() { return idNotificacion; }
    String destino() { return destino; }
    String clave() { return "aviso/" + claveEnvio; }
    int intentos() { return intentos; }
    Estado estado() { return estado; }
}
