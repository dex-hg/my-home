package pe.utp.myhome.alquileres;

import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface RepositorioRegistrosAlquiler extends JpaRepository<Alquiler, Long> {
    interface EstadoPorPropuesta {
        Long getIdPropuesta();
        String getEstado();
    }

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

    @Query("""
            select p.idPropuesta as idPropuesta, a.estado as estado
            from Alquiler a join a.propuesta p where p.idInquilino = :cuenta or p.idPropietario = :cuenta
            """)
    List<EstadoPorPropuesta> estadosDeCuenta(Long cuenta);

    @Query("""
            select a from Alquiler a join fetch a.propuesta p
            where p.idInquilino = :cuenta and a.estado = 'ACTIVO'
            order by a.confirmadoEn desc, a.idAlquiler desc
            """)
    List<Alquiler> resumirActivosRecibidos(Long cuenta, Pageable pagina);
}
