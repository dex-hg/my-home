package pe.utp.myhome.seguridad;

import jakarta.persistence.EntityManager;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpMethod;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.Validaciones;
import pe.utp.myhome.cuenta.RepositorioUsuarios;
import pe.utp.myhome.cuenta.Usuario;

@Service
public class ServicioSesion {
    private static final String SESION_CONSULTADA = ServicioSesion.class.getName() + ".usuario";
    private final RepositorioUsuarios usuarios;
    private final PasswordEncoder codificador;
    private final LimiteAcceso limite;
    private final EntityManager entidades;

    public ServicioSesion(RepositorioUsuarios usuarios, PasswordEncoder codificador, LimiteAcceso limite,
                          EntityManager entidades) {
        this.usuarios = usuarios;
        this.codificador = codificador;
        this.limite = limite;
        this.entidades = entidades;
    }

    public Usuario actual() {
        UsuarioAutenticado principal = principalActual();
        if (principal == null) { return null; }
        if ((!TransactionSynchronizationManager.isActualTransactionActive()
                || TransactionSynchronizationManager.isCurrentTransactionReadOnly())
                && RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes atributos
                && atributos.getRequest().getAttribute(SESION_CONSULTADA) instanceof UsuarioConsultado consulta
                && consulta.principal() == principal) {
            return consulta.usuario();
        }
        return consultar(principal);
    }

    private Usuario consultar(UsuarioAutenticado principal) {
        return usuarios.findById(principal.getIdentificador())
                .filter(principal::sesionVigentePara).orElse(null);
    }

    private UsuarioAutenticado principalActual() {
        Authentication identidad = SecurityContextHolder.getContext().getAuthentication();
        return identidad != null && identidad.isAuthenticated()
                && identidad.getPrincipal() instanceof UsuarioAutenticado principal ? principal : null;
    }

    public Usuario exigirUsuario() {
        Usuario usuario = actual();
        if (usuario == null) { throw ExcepcionOperacion.prohibido(); }
        return usuario;
    }

    public String destinoInicial() {
        return switch (exigirUsuario().getRol()) {
            case "ADMIN" -> "/?vista=admin";
            case "PROPIETARIO", "INQUILINO" -> "/?vista=panel";
            default -> "/?vista=buscar";
        };
    }

    public Usuario exigirRol(String rol) {
        Usuario usuario = exigirUsuario();
        if (!rol.equals(usuario.getRol())) { throw ExcepcionOperacion.prohibido(); }
        return usuario;
    }

    public Usuario exigirPrincipal() {
        Usuario administrador = exigirRol("ADMIN");
        if (!administrador.isAdministradorPrincipal()) { throw ExcepcionOperacion.prohibido(); }
        return administrador;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Usuario confirmarPrincipal(String contrasena) {
        Usuario administrador = bloquearUsuario();
        if (!administrador.isAdministradorPrincipal()) { throw ExcepcionOperacion.prohibido(); }
        comprobarContrasena(administrador, contrasena);
        return administrador;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Usuario bloquearUsuario() {
        UsuarioAutenticado principal = principalActual();
        if (principal == null) { throw ExcepcionOperacion.prohibido(); }
        Usuario usuario = bloquearCuenta(principal.getIdentificador());
        exigirSesionVigente(usuario);
        return usuario;
    }

    public void exigirSesionVigente(Usuario usuario) {
        UsuarioAutenticado principal = principalActual();
        if (principal == null || !usuario.getIdUsuario().equals(principal.getIdentificador())
                || !principal.sesionVigentePara(usuario)) {
            throw ExcepcionOperacion.prohibido();
        }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Usuario bloquearCuenta(Long identificador) {
        Usuario usuario = usuarios.buscarBloqueado(identificador).orElseThrow(ExcepcionOperacion::noEncontrado);
        // La cuenta puede haberse cargado antes de obtener el bloqueo.
        entidades.refresh(usuario);
        return usuario;
    }

    public record CuentasBloqueadas(Usuario primera, Usuario segunda) { }

    @Transactional(propagation = Propagation.MANDATORY)
    public CuentasBloqueadas bloquearCuentas(Long primera, Long segunda) {
        if (primera.equals(segunda)) {
            Usuario usuario = bloquearCuenta(primera);
            return new CuentasBloqueadas(usuario, usuario);
        }
        if (primera < segunda) { return new CuentasBloqueadas(bloquearCuenta(primera), bloquearCuenta(segunda)); }
        Usuario menor = bloquearCuenta(segunda);
        return new CuentasBloqueadas(bloquearCuenta(primera), menor);
    }

    boolean prepararSolicitud(HttpServletRequest solicitud) {
        UsuarioAutenticado principal = principalActual();
        if (principal == null) { return false; }
        Usuario usuario = consultar(principal);
        if (usuario == null) { return true; }
        if (HttpMethod.GET.matches(solicitud.getMethod()) || HttpMethod.HEAD.matches(solicitud.getMethod())) {
            solicitud.setAttribute(SESION_CONSULTADA, new UsuarioConsultado(principal, usuario));
        }
        return false;
    }

    private record UsuarioConsultado(UsuarioAutenticado principal, Usuario usuario) { }

    @Transactional(propagation = Propagation.MANDATORY)
    public void comprobarContrasena(Usuario usuario, String contrasena) {
        if (contrasena == null || contrasena.isBlank()) {
            throw ExcepcionOperacion.datosInvalidos("Escribe tu contraseña actual para confirmar la acción.");
        }
        limite.comprobar("confirmacion-cuenta:" + usuario.getIdUsuario());
        if (!codificador.matches(Validaciones.contrasena(contrasena), usuario.getContrasenaHash())) {
            throw ExcepcionOperacion.datosInvalidos("La contraseña actual no es correcta.");
        }
    }
}
