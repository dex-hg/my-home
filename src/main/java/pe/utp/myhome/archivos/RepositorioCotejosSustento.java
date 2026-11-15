package pe.utp.myhome.archivos;

import java.time.OffsetDateTime;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface RepositorioCotejosSustento extends JpaRepository<CotejoSustento, Long> {
    Optional<CotejoSustento> findByIdInmuebleAndEdicion(Long inmueble, int edicion);

    @Modifying
    @Query("update CotejoSustento c set c.estado = :nuevo where c.idInmueble = :inmueble and c.estado = :anterior")
    void superar(Long inmueble, CotejoSustento.Estado anterior, CotejoSustento.Estado nuevo);

    @Query(value = """
            SELECT * FROM cotejos_sustento WHERE estado = 'PENDIENTE' AND proximo_intento <= :ahora
            ORDER BY proximo_intento, id_cotejo LIMIT 1 FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    Optional<CotejoSustento> tomarSiguiente(OffsetDateTime ahora);
}
