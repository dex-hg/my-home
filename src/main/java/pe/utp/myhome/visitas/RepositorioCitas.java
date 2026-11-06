package pe.utp.myhome.visitas;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RepositorioCitas extends JpaRepository<CitaVisita, Long> {
    interface Ocupacion {
        Long getIdInmueble();
        OffsetDateTime getInicioVisita();
    }

    Optional<CitaVisita> findByIdInmuebleAndInicioVisitaAndEstadoCita(Long inmueble, OffsetDateTime inicio, String estado);

    boolean existsByIdInquilinoAndInicioVisitaAndEstadoCita(Long visitante, OffsetDateTime inicio, String estado);

    long countByIdInquilinoAndEstadoCitaAndInicioVisitaAfter(Long visitante, String estado, OffsetDateTime ahora);

    List<CitaVisita> findByIdInmuebleAndEstadoCitaAndInicioVisitaAfter(Long inmueble, String estado, OffsetDateTime ahora);

    @Query("select c.idInmueble from CitaVisita c where c.idCita = :cita")
    Optional<Long> buscarIdInmueble(@Param("cita") Long cita);

    @Query("""
            select c.idInmueble as idInmueble, c.inicioVisita as inicioVisita from CitaVisita c
            where c.idInmueble in :inmuebles and c.estadoCita = 'CONFIRMADA'
              and c.inicioVisita between :desde and :hasta
            """)
    List<Ocupacion> ocupaciones(@Param("inmuebles") Collection<Long> inmuebles,
                               @Param("desde") OffsetDateTime desde, @Param("hasta") OffsetDateTime hasta);

    @Query("""
            select c.inicioVisita from CitaVisita c where c.idInquilino = :visitante
              and c.estadoCita = 'CONFIRMADA' and c.inicioVisita between :desde and :hasta
            """)
    List<OffsetDateTime> horariosOcupados(@Param("visitante") Long visitante,
                                        @Param("desde") OffsetDateTime desde, @Param("hasta") OffsetDateTime hasta);

    @Query("select c from CitaVisita c where c.idInquilino = :inquilino order by c.idCita desc")
    List<CitaVisita> listarDeInquilino(@Param("inquilino") Long inquilino);

    @Query("select c from CitaVisita c, Inmueble i where c.idInmueble = i.idInmueble and i.idPropietario = :propietario order by c.idCita desc")
    List<CitaVisita> listarDePropietario(@Param("propietario") Long propietario);

    @Query("""
            select count(c) from CitaVisita c, Inmueble i where c.idInmueble = i.idInmueble
              and i.idPropietario = :propietario and c.estadoCita = 'CONFIRMADA' and c.inicioVisita > :ahora
            """)
    long contarActivasDePropietario(@Param("propietario") Long propietario, @Param("ahora") OffsetDateTime ahora);
}
