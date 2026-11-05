package pe.utp.myhome.repository;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import pe.utp.myhome.model.Usuario;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {
    @Query("select u from Usuario u where lower(trim(u.correo)) = :correo")
    Optional<Usuario> buscarPorCorreo(@Param("correo") String correo);

    @Query("select count(u) > 0 from Usuario u where u.dni = :dni")
    boolean existeDni(@Param("dni") String dni);
}
