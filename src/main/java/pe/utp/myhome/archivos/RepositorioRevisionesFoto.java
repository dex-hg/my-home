package pe.utp.myhome.archivos;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface RepositorioRevisionesFoto extends JpaRepository<RevisionFoto, Long> {
    List<RevisionFoto> findByIdLoteOrderByIdRevision(Long lote);

    @Query(value = """
            SELECT * FROM revisiones_foto WHERE estado = 'PENDIENTE' AND proximo_intento <= :ahora
            ORDER BY proximo_intento, id_revision LIMIT 1 FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    Optional<RevisionFoto> tomarSiguiente(OffsetDateTime ahora);

    @Query("""
            select r as revision, l.edicion as edicion from RevisionFoto r join LoteFotos l on r.idLote = l.idLote
            where l.idInmueble = :inmueble order by r.idRevision desc
            """)
    List<Historial> historial(Long inmueble, Pageable pagina);

    @Query("""
            select i.idInmueble as idInmueble, i.titulo as titulo, count(r) as total
            from RevisionFoto r join LoteFotos l on r.idLote = l.idLote join Inmueble i on l.idInmueble = i.idInmueble
            where r.estado = :estado
            group by i.idInmueble, i.titulo order by min(r.idRevision)
            """)
    List<ServicioModeracionFotos.InmueblePendiente> pendientes(RevisionFoto.Estado estado, Pageable pagina);

    interface Historial {
        RevisionFoto getRevision();
        int getEdicion();
    }
}
