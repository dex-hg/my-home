package pe.utp.myhome.cuenta;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "verificaciones_correo")
class VerificacionCorreo {
    enum Finalidad {
        INGRESO("Completa tu inicio de sesión"), VERIFICAR_CORREO("Confirma tu correo"), ACTIVAR("Activa la verificación en dos pasos"),
        ALTA_CUENTA("Confirma tu correo para crear la cuenta"),
        DESACTIVAR("Confirma la desactivación de los dos pasos"), AUTORIZAR_CAMBIO("Autoriza el cambio de correo"),
        CAMBIAR_CORREO("Confirma tu nuevo correo"), INVITAR("Confirma la invitación administrativa"),
        REVOCAR("Confirma la revocación de una invitación"),
        CONCEDER_ADMIN("Confirma la concesión de acceso administrativo"),
        DESINVITAR("Confirma el retiro de acceso administrativo"),
        VETAR_CUENTA("Confirma el veto de la cuenta"),
        LEVANTAR_VETO("Confirma el levantamiento del veto");

        private final String asunto;
        Finalidad(String asunto) { this.asunto = asunto; }
        String asunto() { return asunto; }
    }

    @Id
    private UUID id;
    @Column(nullable = false)
    private Long idUsuario;
    @Enumerated(EnumType.STRING)
    @Column(length = 32, nullable = false)
    private Finalidad finalidad;
    @Column(length = 120, nullable = false)
    private String destino;
    @Column(length = 120)
    private String objetivo;
    @Column(nullable = false)
    private long versionAcceso;
    @Column(length = 64, nullable = false)
    private String huella;
    @Column(nullable = false)
    private OffsetDateTime caducaEn;
    @Column(nullable = false)
    private OffsetDateTime limiteEn;
    @Column(nullable = false)
    private OffsetDateTime reenviarDesde;
    @Column(nullable = false)
    private int intentos;

    protected VerificacionCorreo() { }

    VerificacionCorreo(UUID id, Usuario usuario, Finalidad finalidad, String destino, String objetivo, OffsetDateTime ahora) {
        this.id = id;
        idUsuario = usuario.getIdUsuario();
        versionAcceso = usuario.getVersionAcceso();
        this.finalidad = finalidad;
        this.destino = destino;
        this.objetivo = objetivo;
        limiteEn = ahora.plusMinutes(30);
        reenviarDesde = ahora;
        intentos = 5;
    }

    void emitir(String huella, OffsetDateTime ahora) {
        this.huella = huella;
        caducaEn = ahora.plusMinutes(10);
        if (caducaEn.isAfter(limiteEn)) { caducaEn = limiteEn; }
        reenviarDesde = ahora.plusMinutes(1);
    }

    boolean puedeReenviar(OffsetDateTime ahora) { return !ahora.isBefore(reenviarDesde); }
    boolean vigente(OffsetDateTime ahora) { return limiteEn.isAfter(ahora) && intentos > 0; }
    boolean codigoVigente(OffsetDateTime ahora) { return caducaEn.isAfter(ahora); }
    int descontarIntento() { return --intentos; }
    boolean correspondeA(Usuario usuario, Finalidad accion) {
        return idUsuario.equals(usuario.getIdUsuario()) && versionAcceso == usuario.getVersionAcceso()
                && finalidad == accion && usuario.accesoDisponible(OffsetDateTime.now())
                && (accion == Finalidad.CAMBIAR_CORREO || Objects.equals(destino, usuario.getCorreo()));
    }

    UUID id() { return id; }
    Long cuenta() { return idUsuario; }
    Finalidad finalidad() { return finalidad; }
    String destino() { return destino; }
    String objetivo() { return objetivo; }
    String huella() { return huella; }
    OffsetDateTime caducaEn() { return caducaEn; }
}
