package pe.utp.myhome.notificaciones;

import jakarta.persistence.LockModeType;
import java.time.OffsetDateTime;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface RepositorioEnviosNotificacion extends JpaRepository<EnvioNotificacion, Long> {
    @Query(value = """
            SELECT * FROM envios_notificacion WHERE estado = 'PENDIENTE' AND siguiente_en <= :ahora
            ORDER BY siguiente_en, id_notificacion LIMIT 1 FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    Optional<EnvioNotificacion> tomarSiguiente(@Param("ahora") OffsetDateTime ahora);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from EnvioNotificacion e where e.idNotificacion = :id")
    Optional<EnvioNotificacion> buscarBloqueado(@Param("id") Long id);
}
