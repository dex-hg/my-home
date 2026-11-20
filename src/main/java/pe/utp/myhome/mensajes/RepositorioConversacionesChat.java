package pe.utp.myhome.mensajes;

import java.time.OffsetDateTime;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface RepositorioConversacionesChat extends JpaRepository<ConversacionChat, Long> {
    Optional<ConversacionChat> findByIdInmuebleAndIdPropietarioAndIdInquilino(Long inmueble, Long propietario, Long inquilino);

    @Query("""
            select c from ConversacionChat c
            where c.idConversacion = :id and (c.idPropietario = :cuenta or c.idInquilino = :cuenta)
            """)
    Optional<ConversacionChat> buscarParticipante(@Param("id") Long id, @Param("cuenta") Long cuenta);

    @Query("""
            select c.idConversacion as idConversacion, i.titulo as titulo, u.nombreCompleto as contraparte,
              c.ultimaActividad as ultimaActividad,
              exists (select 1 from MensajeChat m join Notificacion n on n.idReferencia = m.idMensaje
                  where m.idConversacion = c.idConversacion and n.idDestinatario = :cuenta
                    and n.tipo = pe.utp.myhome.notificaciones.TipoNotificacion.MENSAJE_CHAT
                    and n.fechaLectura is null) as sinLeer
            from ConversacionChat c
            join Inmueble i on i.idInmueble = c.idInmueble
            join Usuario u on u.idUsuario = case when c.idPropietario = :cuenta then c.idInquilino else c.idPropietario end
            where c.idPropietario = :cuenta or c.idInquilino = :cuenta
            order by c.ultimaActividad desc, c.idConversacion desc
            """)
    Slice<Resumen> listar(@Param("cuenta") Long cuenta, Pageable pagina);

    interface Resumen {
        Long getIdConversacion();
        String getTitulo();
        String getContraparte();
        OffsetDateTime getUltimaActividad();
        boolean isSinLeer();
        default String getFechaVisible() { return ServicioChat.fechaVisible(getUltimaActividad()); }
    }
}
