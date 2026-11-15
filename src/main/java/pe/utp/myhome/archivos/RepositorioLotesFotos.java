package pe.utp.myhome.archivos;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

interface RepositorioLotesFotos extends JpaRepository<LoteFotos, Long> {
    Optional<LoteFotos> findByIdInmuebleAndEstado(Long inmueble, LoteFotos.Estado estado);
}
