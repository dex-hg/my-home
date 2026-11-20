package pe.utp.myhome.mensajes;

import jakarta.persistence.LockModeType;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface RepositorioMensajesChat extends JpaRepository<MensajeChat, Long> {
    long countByIdRemitenteAndEnviadoEnGreaterThan(Long remitente, OffsetDateTime desde);

    @Query("""
            select m from MensajeChat m where m.idConversacion = :hilo
              and (:antes is null or m.idMensaje < :antes) order by m.idMensaje desc
            """)
    List<MensajeChat> listar(@Param("hilo") Long hilo, @Param("antes") Long antes, Pageable limite);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from MensajeChat m where m.idMensaje = :id and m.idConversacion = :hilo")
    Optional<MensajeChat> buscarBloqueado(@Param("id") Long id, @Param("hilo") Long hilo);
}
