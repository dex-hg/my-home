package pe.utp.myhome.inmuebles;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import pe.utp.myhome.notificaciones.TipoNotificacion;

public interface RepositorioInmuebles extends JpaRepository<Inmueble, Long> {
    String CRITERIO_PUBLICO = """
            i.estadoDisponibilidad = 'DISPONIBLE' and i.pausadoEn is null
              and i.selloVerificacion in ('APROBADO', 'PROPIETARIO VERIFICADO', 'REPRESENTANTE AUTORIZADO')
              and i.titulo is not null and i.zonaSjl is not null and i.precioMensualSoles > 0
              and i.habitaciones is not null and i.areaM2 is not null
              and exists (select 1 from Usuario u where u.idUsuario = i.idPropietario
                  and u.rol = 'PROPIETARIO' and u.estadoCuenta = 'ACTIVO'
                  and (u.vetadoHasta is null or u.vetadoHasta <= current_timestamp))
            """;

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Inmueble i where i.idInmueble = :identificador")
    Optional<Inmueble> buscarBloqueado(@Param("identificador") Long identificador);

    @Query("select i from Inmueble i where i.idPropietario = :propietario order by i.idInmueble desc")
    List<Inmueble> listarDePropietario(@Param("propietario") Long propietario);

    @Query("select i from Inmueble i where " + CRITERIO_PUBLICO + " order by i.idInmueble desc")
    List<Inmueble> listarPublicos();

    @Query("select i from Inmueble i where " + CRITERIO_PUBLICO + " order by i.idInmueble desc")
    List<Inmueble> listarPublicos(Pageable pagina);

    @Query("select i from Inmueble i where i.idInmueble in :identificadores and " + CRITERIO_PUBLICO)
    List<Inmueble> listarPublicosEntre(@Param("identificadores") Collection<Long> identificadores);

    @Query("select i from Inmueble i where " + CRITERIO_PUBLICO + """
            and i.idPropietario <> :cuenta
            and not exists (select 1 from Notificacion n where n.idDestinatario = :cuenta
                and n.tipo = :tipo and n.idReferencia = i.idInmueble)
            """)
    List<Inmueble> listarPublicosSinAviso(Long cuenta, TipoNotificacion tipo);

    @Query("select count(i) > 0 from Inmueble i where i.idInmueble = :identificador and " + CRITERIO_PUBLICO)
    boolean estaPublicado(@Param("identificador") Long identificador);
}
