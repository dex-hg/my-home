package pe.utp.myhome.mensajes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;

@Entity
@Table(name = "mensajes_chat")
class MensajeChat {
    static final int MAXIMO_CARACTERES = 1200;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idMensaje;
    @Column(nullable = false)
    private Long idConversacion;
    @Column(nullable = false)
    private Long idRemitente;
    @Column(length = MAXIMO_CARACTERES)
    private String contenido;
    @Column(nullable = false)
    private OffsetDateTime enviadoEn;

    protected MensajeChat() { }

    MensajeChat(Long conversacion, Long remitente, String texto, OffsetDateTime fecha) {
        idConversacion = conversacion;
        idRemitente = remitente;
        contenido = texto;
        enviadoEn = fecha;
    }

    Long id() { return idMensaje; }
    Long conversacion() { return idConversacion; }
    Long remitente() { return idRemitente; }
    String contenido() { return contenido; }
    OffsetDateTime enviadoEn() { return enviadoEn; }

    void retirar() { contenido = null; }
}
