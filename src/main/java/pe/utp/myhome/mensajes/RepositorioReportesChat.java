package pe.utp.myhome.mensajes;

import jakarta.persistence.LockModeType;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface RepositorioReportesChat extends JpaRepository<ReporteMensaje, Long> {
    boolean existsByIdMensaje(Long mensaje);
    long countByEstado(ReporteMensaje.Estado estado);

    @Query("select r.idMensaje from ReporteMensaje r where r.idDenunciante = :cuenta and r.idMensaje in :mensajes")
    Set<Long> reportadosPor(@Param("cuenta") Long cuenta, @Param("mensajes") Collection<Long> mensajes);

    @Query("""
            select r.idReporte as idReporte, i.titulo as titulo, r.motivo as motivo,
                r.estado as estado, r.reportadoEn as reportadoEn, r.resueltoEn as resueltoEn
            from ReporteMensaje r
            join MensajeChat m on m.idMensaje = r.idMensaje
            join ConversacionChat c on c.idConversacion = m.idConversacion
            join Inmueble i on i.idInmueble = c.idInmueble
            where m.idRemitente = :cuenta order by r.idReporte desc
            """)
    Slice<Historial> historial(@Param("cuenta") Long cuenta, Pageable pagina);

    String CONSULTA_MESA = """
            select r.idReporte as idReporte, i.titulo as titulo, r.motivo as motivo,
                r.estado as estado, r.reportadoEn as reportadoEn, r.resueltoEn as resueltoEn,
                u.nombreCompleto as remitente, d.nombreCompleto as denunciante,
                a.nombreCompleto as moderador, r.contenidoDenunciado as contenidoDenunciado
            from ReporteMensaje r
            join MensajeChat m on m.idMensaje = r.idMensaje
            join ConversacionChat c on c.idConversacion = m.idConversacion
            join Inmueble i on i.idInmueble = c.idInmueble
            join Usuario u on u.idUsuario = m.idRemitente
            join Usuario d on d.idUsuario = r.idDenunciante
            left join Usuario a on a.idUsuario = r.idModerador
            """;

    @Query(CONSULTA_MESA + """
            where (r.resueltoEn is null and :resueltos = false) or (r.resueltoEn is not null and :resueltos = true)
            order by r.idReporte desc
            """)
    Slice<Expediente> listarMesa(@Param("resueltos") boolean resueltos, Pageable pagina);

    @Query(CONSULTA_MESA + "where r.idReporte = :id")
    Optional<Expediente> buscarExpediente(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from ReporteMensaje r where r.idReporte = :id")
    Optional<ReporteMensaje> buscarBloqueado(@Param("id") Long id);

    interface Historial {
        Long getIdReporte();
        String getTitulo();
        ReporteMensaje.Motivo getMotivo();
        ReporteMensaje.Estado getEstado();
        OffsetDateTime getReportadoEn();
        OffsetDateTime getResueltoEn();
        default String getFechaVisible() { return ServicioChat.fechaVisible(getReportadoEn()); }
        default String getResolucionVisible() { return ServicioChat.fechaVisible(getResueltoEn()); }
    }

    interface Expediente extends Historial {
        String getRemitente();
        String getDenunciante();
        String getModerador();
        String getContenidoDenunciado();
    }
}
