package pe.utp.myhome.alquileres;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface RepositorioContratosAlquiler extends JpaRepository<ContratoAlquiler, Long> {
    @Query("""
            select c.idContrato as idContrato, c.adjuntadoPor as adjuntadoPor, c.nombre as nombre,
                c.fechaCarga as fechaCarga, c.numeroVersion as numeroVersion
            from ContratoAlquiler c where c.idAlquiler = :alquiler order by c.numeroVersion desc
            """)
    List<ContratoAlquiler.Resumen> resumir(Long alquiler);

    Optional<ContratoAlquiler> findByIdAlquilerAndIdContrato(Long alquiler, Long contrato);
    boolean existsByIdAlquilerAndHuella(Long alquiler, String huella);
    int countByIdAlquiler(Long alquiler);
}
