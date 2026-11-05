package pe.utp.myhome.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import pe.utp.myhome.model.CitaVisita;

public interface CitaVisitaRepository extends JpaRepository<CitaVisita, Long> {
    @Query("select c from CitaVisita c where c.idInmueble = :inmueble and c.fechaHoraVisita = :horario and (c.estadoCita is null or c.estadoCita <> 'CANCELADA')")
    Optional<CitaVisita> buscarActiva(@Param("inmueble") Long inmueble, @Param("horario") String horario);

    @Query("select c from CitaVisita c where c.idInquilino = :inquilino order by c.idCita desc")
    List<CitaVisita> listarDeInquilino(@Param("inquilino") Long inquilino);

    @Query("select c from CitaVisita c, Inmueble i where c.idInmueble = i.idInmueble and i.idPropietario = :propietario order by c.idCita desc")
    List<CitaVisita> listarDePropietario(@Param("propietario") Long propietario);
}
