package pe.utp.myhome.archivos;

import jakarta.persistence.*;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "lotes_fotos")
class LoteFotos {
    enum Estado { ACTIVO, CERRADO, SUPERADO }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idLote;
    private Long idInmueble;
    private int edicion;
    private Long idPortadaPreferida;
    private Long idPortadaAnterior;
    @JdbcTypeCode(SqlTypes.ARRAY)
    private Long[] retirar;
    @Enumerated(EnumType.STRING)
    @Column(length = 12, nullable = false)
    private Estado estado = Estado.ACTIVO;
    private OffsetDateTime creadoEn;

    protected LoteFotos() { }

    LoteFotos(Long inmueble, int edicion, Long preferida, Long anterior, Collection<Long> retirar, OffsetDateTime ahora) {
        idInmueble = inmueble;
        this.edicion = edicion;
        idPortadaPreferida = preferida;
        idPortadaAnterior = anterior;
        this.retirar = retirar.toArray(Long[]::new);
        creadoEn = ahora;
    }

    Long id() { return idLote; }
    Long inmueble() { return idInmueble; }
    Long portadaPreferida() { return idPortadaPreferida; }
    Long portadaAnterior() { return idPortadaAnterior; }
    List<Long> retiros() { return List.of(retirar); }
    boolean activo() { return estado == Estado.ACTIVO; }
    void superar() { estado = Estado.SUPERADO; }
    void cerrar() { estado = Estado.CERRADO; }
}
