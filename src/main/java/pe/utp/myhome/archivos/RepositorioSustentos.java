package pe.utp.myhome.archivos;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface RepositorioSustentos extends JpaRepository<SustentoAnuncio, Long> {
    Optional<SustentoAnuncio> findByIdInmuebleAndIdSustento(Long idInmueble, Long idSustento);

    @Query("""
            select s.idSustento as idSustento, s.nombre as nombre, s.numeroVersion as numeroVersion,
                   s.fechaCarga as fechaCarga
            from SustentoAnuncio s where s.idSustento in :identificadores
            """)
    List<SustentoAnuncio.Resumen> resumir(Collection<Long> identificadores);

    @Query("select coalesce(max(s.numeroVersion), 0) from SustentoAnuncio s where s.idInmueble = :idInmueble")
    int ultimaVersion(Long idInmueble);
}
