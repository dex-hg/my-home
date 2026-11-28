package pe.utp.myhome.visitas;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import pe.utp.myhome.inmuebles.Inmueble;

public interface RepositorioCitas extends JpaRepository<CitaVisita, Long> {
    Optional<CitaVisita> findByIdInmuebleAndInicioVisitaAndEstadoCita(Long inmueble, OffsetDateTime inicio, String estado);

    long countByIdInquilinoAndEstadoCitaAndInicioVisitaAfter(Long visitante, String estado, OffsetDateTime ahora);

    List<CitaVisita> findByIdInmuebleAndEstadoCitaAndInicioVisitaAfter(Long inmueble, String estado, OffsetDateTime ahora);

    interface VisitaAfectada {
        CitaVisita getCita();
        Long getIdPropietario();
    }

    @Query("""
            select c as cita, i.idPropietario as idPropietario from CitaVisita c
            left join Inmueble i on i.idInmueble = c.idInmueble
            where c.estadoCita = 'CONFIRMADA' and c.inicioVisita > :ahora
              and (c.idInquilino = :cuenta or i.idPropietario = :cuenta)
            order by c.idCita
            """)
    List<VisitaAfectada> listarFuturasDeCuenta(@Param("cuenta") Long cuenta, @Param("ahora") OffsetDateTime ahora);

    @Query("select c.idInmueble from CitaVisita c where c.idCita = :cita")
    Optional<Long> buscarIdInmueble(@Param("cita") Long cita);

    @Query("""
            select c.inicioVisita from CitaVisita c
            where c.estadoCita = 'CONFIRMADA' and c.inicioVisita > :desde and c.inicioVisita < :hasta
              and c.idInquilino in (:visitante, :propietario)
            union all
            select c.inicioVisita from CitaVisita c, Inmueble i
            where c.idInmueble = i.idInmueble and i.idPropietario in (:visitante, :propietario)
              and c.estadoCita = 'CONFIRMADA' and c.inicioVisita > :desde and c.inicioVisita < :hasta
            """)
    List<OffsetDateTime> ocupaciones(@Param("visitante") Long visitante, @Param("propietario") Long propietario,
                                     @Param("desde") OffsetDateTime desde, @Param("hasta") OffsetDateTime hasta);

    interface VisitaPropia {
        CitaVisita getCita();
        Inmueble getInmueble();
    }

    @Query("""
            select c as cita, i as inmueble from CitaVisita c
            left join Inmueble i on i.idInmueble = c.idInmueble
            where c.idInquilino = :inquilino order by c.idCita desc
            """)
    List<VisitaPropia> listarDeInquilino(@Param("inquilino") Long inquilino);

    @Query("select c from CitaVisita c, Inmueble i where c.idInmueble = i.idInmueble and i.idPropietario = :propietario order by c.idCita desc")
    List<CitaVisita> listarDePropietario(@Param("propietario") Long propietario);

    @Query("""
            select c from CitaVisita c
            where c.idInquilino = :visitante and c.estadoCita = 'CONFIRMADA' and c.inicioVisita > :ahora
            order by c.inicioVisita, c.idCita
            """)
    List<CitaVisita> proximasDeInquilino(@Param("visitante") Long visitante,
                                       @Param("ahora") OffsetDateTime ahora, Pageable pagina);

    @Query("""
            select c from CitaVisita c, Inmueble i where c.idInmueble = i.idInmueble
              and i.idPropietario = :propietario and c.estadoCita = 'CONFIRMADA' and c.inicioVisita > :ahora
            order by c.inicioVisita, c.idCita
            """)
    List<CitaVisita> proximasDePropietario(@Param("propietario") Long propietario,
                                         @Param("ahora") OffsetDateTime ahora, Pageable pagina);

    @Query("""
            select count(c) from CitaVisita c, Inmueble i where c.idInmueble = i.idInmueble
              and i.idPropietario = :propietario and c.estadoCita = 'CONFIRMADA' and c.inicioVisita > :ahora
            """)
    long contarActivasDePropietario(@Param("propietario") Long propietario, @Param("ahora") OffsetDateTime ahora);
}
