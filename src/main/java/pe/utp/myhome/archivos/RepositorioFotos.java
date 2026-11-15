package pe.utp.myhome.archivos;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface RepositorioFotos extends JpaRepository<FotoAnuncio, Long> {
    @Query("""
            select f.idFoto as idFoto, f.nombre as nombre from FotoAnuncio f
            where f.idInmueble = :idInmueble and f.publicada order by f.idFoto
            """)
    List<FotoAnuncio.Resumen> resumir(Long idInmueble);

    @Query("""
            select f.contenido from FotoAnuncio f
            where f.idInmueble = :idInmueble and f.idFoto = :idFoto and (f.publicada = true or :privada = true)
            """)
    Optional<byte[]> contenido(Long idInmueble, Long idFoto, boolean privada);

    @Query("""
            select f.miniatura from FotoAnuncio f
            where f.idInmueble = :idInmueble and f.idFoto = :idFoto and (f.publicada = true or :privada = true)
            """)
    Optional<byte[]> miniatura(Long idInmueble, Long idFoto, boolean privada);

    @Modifying
    @Query("update FotoAnuncio f set f.publicada = true where f.idInmueble = :idInmueble and f.idFoto in :ids and not f.publicada")
    int publicar(Long idInmueble, Collection<Long> ids);

    @Modifying
    @Query("delete from FotoAnuncio f where f.idInmueble = :idInmueble and f.idFoto in :identificadores")
    void retirar(Long idInmueble, Collection<Long> identificadores);
}
