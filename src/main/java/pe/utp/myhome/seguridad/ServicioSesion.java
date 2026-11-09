package pe.utp.myhome.seguridad;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.cuenta.RepositorioUsuarios;
import pe.utp.myhome.cuenta.Usuario;

@Service
public class ServicioSesion {
    private final RepositorioUsuarios usuarios;

    public ServicioSesion(RepositorioUsuarios usuarios) { this.usuarios = usuarios; }

    public Usuario actual() {
        Authentication identidad = SecurityContextHolder.getContext().getAuthentication();
        if (identidad == null || !identidad.isAuthenticated()
                || !(identidad.getPrincipal() instanceof UsuarioAutenticado principal)) {
            return null;
        }
        return usuarios.findById(principal.getIdentificador())
                .filter(usuario -> principal.credencialVigente(usuario.getContrasenaHash()))
                .filter(usuario -> "ACTIVO".equals(usuario.getEstadoCuenta())).orElse(null);
    }

    public Usuario exigirUsuario() {
        Usuario usuario = actual();
        if (usuario == null) { throw ExcepcionOperacion.prohibido(); }
        return usuario;
    }

    public String destinoInicial() {
        String rol = exigirUsuario().getRol();
        return "/?vista=" + ("ADMIN".equals(rol) ? "admin" : "PROPIETARIO".equals(rol) ? "publicar" : "buscar");
    }

    public Usuario exigirRol(String rol) {
        Usuario usuario = exigirUsuario();
        if (!rol.equals(usuario.getRol())) { throw ExcepcionOperacion.prohibido(); }
        return usuario;
    }
}
