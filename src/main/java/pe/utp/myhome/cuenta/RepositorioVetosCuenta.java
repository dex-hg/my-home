package pe.utp.myhome.cuenta;

import java.time.OffsetDateTime;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

interface RepositorioVetosCuenta extends JpaRepository<VetoCuenta, Long> {
    Page<VetoCuenta> findByIdCuentaOrderByIdVetoDesc(Long cuenta, Pageable pagina);

    Optional<VetoCuenta> findFirstByIdCuentaAndLevantadoEnIsNullAndVenceEnAfterOrderByIdVetoDesc(
            Long cuenta, OffsetDateTime ahora);
}
