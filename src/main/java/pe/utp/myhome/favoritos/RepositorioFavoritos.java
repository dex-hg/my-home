package pe.utp.myhome.favoritos;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface RepositorioFavoritos extends JpaRepository<FavoritoInmueble, Long> {
    @Query("select count(f) > 0 from FavoritoInmueble f where f.idCuenta = :cuenta and f.idInmueble = :inmueble")
    boolean existe(@Param("cuenta") Long cuenta, @Param("inmueble") Long inmueble);

    @Query("select count(f) from FavoritoInmueble f where f.idCuenta = :cuenta")
    long contar(@Param("cuenta") Long cuenta);

    @Query("select f.idInmueble from FavoritoInmueble f where f.idCuenta = :cuenta")
    Set<Long> identificar(@Param("cuenta") Long cuenta);

    List<FavoritoInmueble> findByIdCuentaAndIdInmuebleIn(Long cuenta, Collection<Long> inmuebles);

    @Query("select f from FavoritoInmueble f where f.idCuenta = :cuenta order by f.guardadoEn desc, f.idFavorito desc")
    Page<FavoritoInmueble> listar(@Param("cuenta") Long cuenta, Pageable pagina);

    @Modifying
    @Query("delete from FavoritoInmueble f where f.idCuenta = :cuenta and f.idInmueble = :inmueble")
    void quitar(@Param("cuenta") Long cuenta, @Param("inmueble") Long inmueble);
}
