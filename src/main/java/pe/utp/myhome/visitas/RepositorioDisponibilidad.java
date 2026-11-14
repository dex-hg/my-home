package pe.utp.myhome.visitas;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface RepositorioDisponibilidad extends JpaRepository<DisponibilidadVisitas, Long> {
    @Query("select d from DisponibilidadVisitas d left join fetch d.franjas where d.idInmueble = :inmueble")
    Optional<DisponibilidadVisitas> buscarConFranjas(@Param("inmueble") Long inmueble);
}
