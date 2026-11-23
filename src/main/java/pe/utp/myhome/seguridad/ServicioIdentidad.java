package pe.utp.myhome.seguridad;

import java.util.Set;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.Validaciones;
import pe.utp.myhome.cuenta.RepositorioUsuarios;

@Service
public class ServicioIdentidad implements UserDetailsService {
    private final RepositorioUsuarios usuarios;

    public ServicioIdentidad(RepositorioUsuarios usuarios) { this.usuarios = usuarios; }

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String correo) {
        try {
            return usuarios.buscarPorCorreo(Validaciones.correo(correo))
                    .filter(usuario -> "ACTIVO".equals(usuario.getEstadoCuenta()))
                    .filter(usuario -> usuario.getRol() != null && Set.of("ADMIN", "PROPIETARIO", "INQUILINO", "REPRESENTANTE").contains(usuario.getRol()))
                    .filter(usuario -> usuario.getContrasenaHash() != null
                            && usuario.getContrasenaHash().matches("\\$2[aby]\\$(0[4-9]|1[0-6])\\$[./A-Za-z0-9]{53}"))
                    .map(UsuarioAutenticado::new)
                    .orElseThrow(() -> new UsernameNotFoundException("Credenciales incorrectas."));
        } catch (ExcepcionOperacion excepcion) {
            throw new UsernameNotFoundException("Credenciales incorrectas.");
        }
    }
}
