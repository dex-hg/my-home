package pe.utp.myhome.favoritos;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.OffsetDateTime;

@Entity
@Table(name = "favoritos_inmueble", uniqueConstraints = @UniqueConstraint(name = "uq_myhome_favorito_cuenta_inmueble",
        columnNames = {"id_cuenta", "id_inmueble"}))
class FavoritoInmueble {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idFavorito;
    @Column(nullable = false)
    private Long idCuenta;
    @Column(nullable = false)
    private Long idInmueble;
    @Column(nullable = false, length = 160)
    private String tituloGuardado;
    @Column(nullable = false)
    private OffsetDateTime guardadoEn;

    protected FavoritoInmueble() { }

    FavoritoInmueble(Long cuenta, Long inmueble, String titulo, OffsetDateTime guardadoEn) {
        idCuenta = cuenta;
        idInmueble = inmueble;
        tituloGuardado = titulo;
        this.guardadoEn = guardadoEn;
    }

    Long inmueble() { return idInmueble; }
    String tituloGuardado() { return tituloGuardado; }
}
