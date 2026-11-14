package pe.utp.myhome.inmuebles;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RepositorioInmuebles extends JpaRepository<Inmueble, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Inmueble i where i.idInmueble = :identificador")
    Optional<Inmueble> buscarBloqueado(@Param("identificador") Long identificador);

    @Query("select i from Inmueble i where i.idPropietario = :propietario order by i.idInmueble desc")
    List<Inmueble> listarDePropietario(@Param("propietario") Long propietario);

    @Query("""
            select i from Inmueble i
            where i.estadoDisponibilidad = 'DISPONIBLE'
              and i.selloVerificacion in ('APROBADO', 'PROPIETARIO VERIFICADO', 'REPRESENTANTE AUTORIZADO', 'PENDIENTE DE VALIDACIÓN')
              and not exists (
                  select 1 from Usuario u where u.idUsuario = i.idPropietario and u.vetadoHasta > current_timestamp
              )
            order by i.idInmueble desc
            """)
    List<Inmueble> listarPublicos();
}
