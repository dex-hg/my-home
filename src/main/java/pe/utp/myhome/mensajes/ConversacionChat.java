package pe.utp.myhome.mensajes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.OffsetDateTime;

@Entity
@Table(name = "conversaciones_chat", uniqueConstraints = @UniqueConstraint(
        name = "uq_myhome_conversacion_participantes", columnNames = {"id_inmueble", "id_propietario", "id_inquilino"}))
class ConversacionChat {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idConversacion;
    @Column(nullable = false)
    private Long idInmueble;
    @Column(nullable = false)
    private Long idPropietario;
    @Column(nullable = false)
    private Long idInquilino;
    @Column(nullable = false)
    private OffsetDateTime ultimaActividad;

    protected ConversacionChat() { }

    ConversacionChat(Long inmueble, Long propietario, Long inquilino, OffsetDateTime ahora) {
        idInmueble = inmueble;
        idPropietario = propietario;
        idInquilino = inquilino;
        ultimaActividad = ahora;
    }

    Long id() { return idConversacion; }
    Long inmueble() { return idInmueble; }
    Long propietario() { return idPropietario; }
    Long inquilino() { return idInquilino; }

    void registrarActividad(OffsetDateTime ahora) { ultimaActividad = ahora; }

    Long contraparte(Long cuenta) {
        return idPropietario.equals(cuenta) ? idInquilino : idPropietario;
    }
}
