package pe.utp.myhome.notificaciones;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.UUID;
import pe.utp.myhome.correo.CorreoTransaccional;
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
    @Column(length = 160)
    private String detalleCorreo;
    private Integer versionPlantilla;
    @Column(length = 320)
    private String remitenteEnvio;
    @Column(length = 200)
    private String asuntoEnvio;
    @Column(columnDefinition = "text")
    private String textoEnvio;
    @Column(columnDefinition = "text")
    private String htmlEnvio;

    protected EnvioNotificacion() { }

    EnvioNotificacion(Notificacion aviso, Usuario cuenta, String detalleCorreo) {
        idNotificacion = aviso.getIdNotificacion();
        claveEnvio = UUID.randomUUID();
        destino = cuenta.getCorreo();
        siguienteEn = aviso.getFechaCreacion();
        venceEn = siguienteEn.plusHours(12);
        this.detalleCorreo = detalleCorreo;
    }

    boolean autorizado(Usuario cuenta, TipoNotificacion tipo) {
        return destino.equals(cuenta.getCorreo()) && tipo.autorizaCorreo(cuenta);
    }

    boolean vencio(OffsetDateTime ahora) { return !venceEn.isAfter(ahora); }
    boolean alcanzoLimite() { return intentos >= MAXIMO_INTENTOS; }
    void tomar(OffsetDateTime ahora) {
        intentos++;
        siguienteEn = ahora.plusMinutes(2);
    }

    void reintentar(OffsetDateTime ahora) { siguienteEn = ahora.plusSeconds(30L << (intentos - 1)); }
    void resolver(Estado estado) { this.estado = estado; }

    void fijarMensaje(int version, CorreoTransaccional.Envio mensaje) {
        versionPlantilla = version;
        remitenteEnvio = mensaje.remitente();
        asuntoEnvio = mensaje.contenido().asunto();
        textoEnvio = mensaje.contenido().texto();
        htmlEnvio = mensaje.contenido().html();
    }

    CorreoTransaccional.Envio mensajeFijado() {
        return versionPlantilla == null ? null : new CorreoTransaccional.Envio(remitenteEnvio, destino,
                new CorreoTransaccional.Contenido(asuntoEnvio, textoEnvio, htmlEnvio), clave());
    }

    Long id() { return idNotificacion; }
    String destino() { return destino; }
    String clave() { return "aviso/" + claveEnvio; }
    String detalleCorreo() { return detalleCorreo; }
    int intentos() { return intentos; }
    Estado estado() { return estado; }
}
