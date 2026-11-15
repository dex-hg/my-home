package pe.utp.myhome.archivos;

import jakarta.persistence.*;
import java.time.OffsetDateTime;

@Entity
@Table(name = "cotejos_sustento")
class CotejoSustento {
    enum Estado { PENDIENTE, LISTO, SUPERADO }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idCotejo;
    private Long idInmueble;
    private Long idSustento;
    private int edicion;
    @Enumerated(EnumType.STRING) @Column(length = 12, nullable = false)
    private Estado estado = Estado.PENDIENTE;
    private OffsetDateTime proximoIntento;
    private int intentos;
    private OffsetDateTime terminadoEn;
    @Column(length = 6000)
    private String resultado;

    protected CotejoSustento() { }

    CotejoSustento(Long inmueble, Long sustento, int edicion, OffsetDateTime ahora) {
        idInmueble = inmueble;
        idSustento = sustento;
        this.edicion = edicion;
        proximoIntento = ahora;
    }

    Long id() { return idCotejo; }
    Long inmueble() { return idInmueble; }
    Long sustento() { return idSustento; }
    int edicion() { return edicion; }
    int intentos() { return intentos; }
    boolean pendiente() { return estado == Estado.PENDIENTE; }
    String resultado() { return resultado; }
    OffsetDateTime terminadoEn() { return terminadoEn; }
    void tomar(OffsetDateTime ahora) {
        intentos++;
        proximoIntento = ahora.plusMinutes(2);
    }
    void terminar(String detalle, OffsetDateTime ahora) {
        estado = Estado.LISTO;
        resultado = detalle;
        terminadoEn = ahora;
    }
}
