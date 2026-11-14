package pe.utp.myhome.cuenta;

import jakarta.persistence.LockModeType;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface RepositorioVerificacionesCorreo extends JpaRepository<VerificacionCorreo, UUID> {
    @Query("select v.idUsuario from VerificacionCorreo v where v.id = :id")
    Optional<Long> buscarCuenta(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from VerificacionCorreo v where v.id = :id")
    Optional<VerificacionCorreo> buscarBloqueada(@Param("id") UUID id);

    @Modifying
    @Query("delete from VerificacionCorreo v where v.idUsuario = :cuenta and v.limiteEn <= :ahora")
    void borrarVencidas(@Param("cuenta") Long cuenta, @Param("ahora") OffsetDateTime ahora);

    @Modifying
    @Query("delete from VerificacionCorreo v where v.idUsuario = :cuenta")
    void invalidarDeCuenta(@Param("cuenta") Long cuenta);
}
