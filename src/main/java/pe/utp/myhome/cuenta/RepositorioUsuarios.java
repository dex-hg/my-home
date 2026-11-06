package pe.utp.myhome.cuenta;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RepositorioUsuarios extends JpaRepository<Usuario, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from Usuario u where u.idUsuario = :identificador")
    Optional<Usuario> buscarBloqueado(@Param("identificador") Long identificador);

    @Query("select u from Usuario u where lower(trim(u.correo)) = :correo")
    Optional<Usuario> buscarPorCorreo(@Param("correo") String correo);

    @Query("select count(u) > 0 from Usuario u where u.dni = :dni")
    boolean existeDni(@Param("dni") String dni);
}
