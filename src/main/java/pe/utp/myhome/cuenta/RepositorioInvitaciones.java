package pe.utp.myhome.cuenta;

import jakarta.persistence.LockModeType;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Pageable;

public interface RepositorioInvitaciones extends JpaRepository<InvitacionAdministrativa, Long> {
    @Query("select i from InvitacionAdministrativa i order by i.idInvitacion desc")
    List<InvitacionAdministrativa> listarRecientes(Pageable pagina);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from InvitacionAdministrativa i where i.hashToken = :hash")
    Optional<InvitacionAdministrativa> buscarBloqueada(@Param("hash") String hash);

    @Query("select i.idCreador from InvitacionAdministrativa i where i.hashToken = :hash")
    Optional<Long> buscarCreadorPorHuella(@Param("hash") String hash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from InvitacionAdministrativa i where i.idInvitacion = :id")
    Optional<InvitacionAdministrativa> buscarBloqueadaPorId(@Param("id") Long identificador);

    @Modifying
    @Query("""
            update InvitacionAdministrativa i set i.revocadaEn = :ahora
             where i.correo = :correo and i.usadaEn is null and i.revocadaEn is null
            """)
    int revocarPendientes(@Param("correo") String correo, @Param("ahora") OffsetDateTime ahora);

    @Modifying
    @Query("""
            update InvitacionAdministrativa i set i.revocadaEn = :ahora
             where i.idCreador = :cuenta and i.usadaEn is null and i.revocadaEn is null and i.venceEn > :ahora
            """)
    void revocarDelCreador(@Param("cuenta") Long cuenta, @Param("ahora") OffsetDateTime ahora);

    @Query("select i from InvitacionAdministrativa i where i.hashToken = :hash")
    Optional<InvitacionAdministrativa> buscarPorHuella(@Param("hash") String hashToken);
}
