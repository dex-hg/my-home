package pe.utp.myhome.alquileres;

import java.util.Optional;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface RepositorioRegistrosAlquiler extends JpaRepository<Alquiler, Long> {
    @Query("""
            select a from Alquiler a join fetch a.propuesta p where p.idPropuesta = :propuesta
                and (p.idPropietario = :cuenta or p.idInquilino = :cuenta)
            """)
    Optional<Alquiler> buscarDeParte(Long propuesta, Long cuenta);

    Optional<Alquiler> findFirstByIdInmuebleAndEstadoOrderByFinalizadoEnDescIdAlquilerDesc(Long inmueble, String estado);

    @Query("""
            select count(a) > 0 from Alquiler a join a.propuesta p
            where a.idInmueble = :inmueble and a.estado = 'ACTIVO'
                and p.idPropietario = :propietario and p.idInquilino = :inquilino
            """)
    boolean parejaActiva(Long inmueble, Long propietario, Long inquilino);

    @Query("select a.propuesta.idPropuesta from Alquiler a where a.propuesta.idInquilino = :cuenta and a.estado = 'ACTIVO'")
    Set<Long> propuestasActivasRecibidas(Long cuenta);
}
