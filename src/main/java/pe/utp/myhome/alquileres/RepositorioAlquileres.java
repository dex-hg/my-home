package pe.utp.myhome.alquileres;

import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RepositorioAlquileres extends JpaRepository<PropuestaAlquiler, Long> {
    boolean existsByIdInmuebleAndIdPropietarioAndIdInquilinoAndEstado(
            Long inmueble, Long propietario, Long inquilino, String estado);

    @Query("select p.idInmueble from PropuestaAlquiler p where p.idPropuesta = :propuesta")
    Optional<Long> buscarIdInmueble(@Param("propuesta") Long propuesta);

    @Query("""
            select p from PropuestaAlquiler p where p.idInmueble = :inmueble
              and p.estado in ('PENDIENTE', 'ACEPTADA')
            """)
    Optional<PropuestaAlquiler> buscarVigente(@Param("inmueble") Long inmueble);

    @Query("""
            select p from PropuestaAlquiler p where p.estado = 'PENDIENTE'
              and (p.idPropietario = :cuenta or p.idInquilino = :cuenta)
            order by p.idPropuesta
            """)
    List<PropuestaAlquiler> listarPendientesDeCuenta(@Param("cuenta") Long cuenta);

    @Query("select p from PropuestaAlquiler p where p.idPropietario = :cuenta order by p.fechaPropuesta desc, p.idPropuesta desc")
    List<PropuestaAlquiler> listarEnviadas(@Param("cuenta") Long cuenta);

    @Query("select p from PropuestaAlquiler p where p.idInquilino = :cuenta order by p.fechaPropuesta desc, p.idPropuesta desc")
    List<PropuestaAlquiler> listarRecibidas(@Param("cuenta") Long cuenta);

    @Query("select count(p) from PropuestaAlquiler p where p.idPropietario = :propietario and p.estado = 'PENDIENTE'")
    long contarEnviadasPendientes(@Param("propietario") Long propietario);

    @Query("""
            select p from PropuestaAlquiler p where p.idInquilino = :inquilino and p.estado = 'PENDIENTE'
            order by p.fechaPropuesta desc, p.idPropuesta desc
            """)
    Page<PropuestaAlquiler> recibidasPendientes(@Param("inquilino") Long inquilino, Pageable pagina);
}
