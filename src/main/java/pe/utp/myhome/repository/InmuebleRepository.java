package pe.utp.myhome.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import pe.utp.myhome.model.Inmueble;

@Repository
public interface InmuebleRepository extends JpaRepository<Inmueble, Long> {
}
