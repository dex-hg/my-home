package pe.utp.myhome.notificaciones;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RepositorioNotificaciones extends JpaRepository<Notificacion, Long> {
    @Query("""
            select n from Notificacion n where n.idDestinatario = :cuenta
              and (:soloNoLeidas = false or n.fechaLectura is null) order by n.idNotificacion desc
            """)
    Page<Notificacion> listarPropias(@Param("cuenta") Long cuenta, @Param("soloNoLeidas") boolean soloNoLeidas, Pageable pagina);

    @Query("select n from Notificacion n where n.idNotificacion = :identificador and n.idDestinatario = :cuenta")
    Optional<Notificacion> buscarPropia(@Param("identificador") Long identificador, @Param("cuenta") Long cuenta);

    @Query("select count(n) from Notificacion n where n.idDestinatario = :cuenta and n.fechaLectura is null")
    long contarSinLeer(@Param("cuenta") Long cuenta);

    @Query("""
            select count(n) > 0 from Notificacion n where n.idDestinatario = :cuenta
              and n.tipo = :tipo and n.idReferencia = :referencia
            """)
    boolean existeEvento(@Param("cuenta") Long cuenta, @Param("tipo") TipoNotificacion tipo, @Param("referencia") Long referencia);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update Notificacion n set n.fechaLectura = :fecha
            where n.idNotificacion = :identificador and n.idDestinatario = :cuenta and n.fechaLectura is null
            """)
    int marcarLeida(@Param("identificador") Long identificador, @Param("cuenta") Long cuenta, @Param("fecha") OffsetDateTime fecha);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Notificacion n set n.fechaLectura = :fecha where n.idDestinatario = :cuenta and n.fechaLectura is null")
    int marcarTodasLeidas(@Param("cuenta") Long cuenta, @Param("fecha") OffsetDateTime fecha);

    @Modifying(flushAutomatically = true)
    @Query("""
            update Notificacion n set n.fechaLectura = :fecha
            where n.idDestinatario = :cuenta and n.tipo = :tipo and n.idReferencia = :referencia and n.fechaLectura is null
            """)
    int marcarEventoLeido(@Param("cuenta") Long cuenta, @Param("tipo") TipoNotificacion tipo,
                         @Param("referencia") Long referencia, @Param("fecha") OffsetDateTime fecha);

    @Modifying
    @Query("""
            update Notificacion n set n.fechaLectura = :fecha
            where n.idDestinatario = :cuenta and n.tipo = :tipo and n.fechaLectura is null
              and n.idReferencia in :referencias and n.fechaCreacion <= :fecha
            """)
    int marcarEventosLeidos(@Param("cuenta") Long cuenta, @Param("tipo") TipoNotificacion tipo,
                          @Param("referencias") Collection<Long> referencias, @Param("fecha") OffsetDateTime fecha);
}
