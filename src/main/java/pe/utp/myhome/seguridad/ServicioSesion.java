package pe.utp.myhome.seguridad;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.Validaciones;
import pe.utp.myhome.cuenta.RepositorioUsuarios;
import pe.utp.myhome.cuenta.Usuario;

@Service
public class ServicioSesion {
    private final RepositorioUsuarios usuarios;
    private final PasswordEncoder codificador;
    private final LimiteAcceso limite;

    public ServicioSesion(RepositorioUsuarios usuarios, PasswordEncoder codificador, LimiteAcceso limite) {
        this.usuarios = usuarios;
        this.codificador = codificador;
        this.limite = limite;
    }

    public Usuario actual() {
        UsuarioAutenticado principal = principalActual();
        if (principal == null) { return null; }
        return usuarios.findById(principal.getIdentificador())
                .filter(usuario -> sesionVigente(principal, usuario)).orElse(null);
    }

    private UsuarioAutenticado principalActual() {
        Authentication identidad = SecurityContextHolder.getContext().getAuthentication();
        return identidad != null && identidad.isAuthenticated()
                && identidad.getPrincipal() instanceof UsuarioAutenticado principal ? principal : null;
    }

    private boolean sesionVigente(UsuarioAutenticado principal, Usuario usuario) {
        return principal.credencialVigente(usuario.getContrasenaHash()) && "ACTIVO".equals(usuario.getEstadoCuenta());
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

    @Transactional(propagation = Propagation.MANDATORY)
    public Usuario confirmarAdministrador(String contrasena) {
        UsuarioAutenticado principal = principalActual();
        if (principal == null) { throw ExcepcionOperacion.prohibido(); }
        if (contrasena == null || contrasena.isBlank()) {
            throw ExcepcionOperacion.datosInvalidos("Escribe tu contraseña actual para confirmar la acción.");
        }
        limite.comprobar("confirmacion-admin:" + principal.getIdentificador());
        Usuario administrador = usuarios.buscarBloqueado(principal.getIdentificador())
                .filter(usuario -> sesionVigente(principal, usuario) && "ADMIN".equals(usuario.getRol()))
                .orElseThrow(ExcepcionOperacion::prohibido);
        if (!codificador.matches(Validaciones.contrasena(contrasena), administrador.getContrasenaHash())) {
            throw ExcepcionOperacion.datosInvalidos("La contraseña actual no es correcta.");
        }
        return administrador;
    }
}
