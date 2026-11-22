package pe.utp.myhome.cuenta;

import jakarta.persistence.LockModeType;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.query.Param;

public interface RepositorioUsuarios extends JpaRepository<Usuario, Long> {
    @Query("select u from Usuario u where u.rol = 'ADMIN' order by u.nombreCompleto")
    List<Usuario> listarAdministradores();

    boolean existsByAdministradorPrincipalTrue();

    @Query("""
            select u from Usuario u where locate(:consulta, lower(u.correo)) > 0
                or locate(:consulta, lower(u.nombreCompleto)) > 0
            order by u.nombreCompleto, u.idUsuario
            """)
    Page<Usuario> buscarParaAdministrar(@Param("consulta") String consulta, Pageable pagina);

    @Query("""
            select u from Usuario u where u.rol = 'PROPIETARIO' and u.estadoCuenta = 'ACTIVO'
                and (u.vetadoHasta is null or u.vetadoHasta <= current_timestamp)
            order by u.nombreCompleto, u.correo
            """)
    List<Usuario> listarPropietariosActivos();

    @Query("""
            select count(u) > 0 from Usuario u where u.idUsuario = :cuenta and u.vetadoHasta > current_timestamp
            """)
    boolean estaVetada(@Param("cuenta") Long cuenta);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from Usuario u where u.idUsuario = :identificador")
    Optional<Usuario> buscarBloqueado(@Param("identificador") Long identificador);

    @Query("select u from Usuario u where lower(trim(u.correo)) = :correo")
    Optional<Usuario> buscarPorCorreo(@Param("correo") String correo);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from Usuario u where lower(trim(u.correo)) = :correo")
    Optional<Usuario> buscarBloqueadoPorCorreo(@Param("correo") String correo);

    @Query("select count(u) > 0 from Usuario u where u.dni = :dni")
    boolean existeDni(@Param("dni") String dni);

    @Modifying
    @Query("""
            update Usuario u
               set u.contrasenaHash = :hash, u.estadoCuenta = 'ACTIVO', u.versionAcceso = u.versionAcceso + 1
             where lower(trim(u.correo)) = :correo and u.idRol = :idRol
               and u.rol = 'ADMIN' and u.estadoCuenta = 'REQUIERE_RESTABLECIMIENTO'
            """)
    int recuperarAdministradorPendiente(@Param("correo") String correo, @Param("idRol") Integer idRol,
                                         @Param("hash") String hash);
}
