package pe.utp.myhome.cuenta;

import java.time.OffsetDateTime;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface RepositorioRestablecimientos extends JpaRepository<RestablecimientoContrasena, Long> {
    @Query("select r from RestablecimientoContrasena r where r.huella = :huella")
    Optional<RestablecimientoContrasena> buscarPorHuella(@Param("huella") String huella);

    @Query("select r.idUsuario from RestablecimientoContrasena r where r.idRestablecimiento = :id")
    Optional<Long> buscarCuenta(@Param("id") Long id);

    @Modifying
    @Query("delete from RestablecimientoContrasena r where r.idUsuario = :cuenta")
    void borrarDeCuenta(@Param("cuenta") Long cuenta);

    @Modifying
    @Query("delete from RestablecimientoContrasena r where r.venceEn <= :ahora")
    void borrarVencidos(@Param("ahora") OffsetDateTime ahora);
}
