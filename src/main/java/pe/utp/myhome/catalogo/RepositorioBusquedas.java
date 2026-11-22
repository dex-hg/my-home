package pe.utp.myhome.catalogo;

import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface RepositorioBusquedas extends JpaRepository<BusquedaGuardada, Long> {
    List<BusquedaGuardada> findByIdCuentaOrderByIdBusquedaDesc(Long cuenta);
    Optional<BusquedaGuardada> findByIdBusquedaAndIdCuenta(Long busqueda, Long cuenta);
    List<BusquedaGuardada> findByIdCuentaAndAlertasTrue(Long cuenta);

    @Query("""
            select distinct b.idCuenta from BusquedaGuardada b
            where b.alertas = true and b.idCuenta > :desde order by b.idCuenta
            """)
    List<Long> cuentasConAlertas(Long desde, Pageable pagina);
}
