package pe.utp.myhome.inmuebles;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RepositorioHistorialAnuncios extends JpaRepository<EventoAnuncio, Long> {
    @Query("select e from EventoAnuncio e where e.idInmueble = :inmueble order by e.idEvento desc")
    List<EventoAnuncio> listarDeInmueble(@Param("inmueble") Long inmueble);
}
