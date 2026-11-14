package pe.utp.myhome.cuenta;

import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.cuenta.ServicioVerificacionesCorreo.CodigoInvalido;
import pe.utp.myhome.cuenta.ServicioVerificacionesCorreo.Emision;
import pe.utp.myhome.seguridad.UsuarioAutenticado;
import static pe.utp.myhome.cuenta.VerificacionCorreo.Finalidad.INGRESO;

@Service
class ServicioIngresoCorreo {
    private final RepositorioUsuarios usuarios;
    private final ServicioVerificacionesCorreo verificaciones;
    private final RepositorioVetosCuenta vetos;

    record Inicio(boolean requiereCodigo, Emision emision) { }

    static final class AccesoVetado extends ExcepcionOperacion {
        AccesoVetado(String mensaje) { super(HttpStatus.FORBIDDEN, mensaje); }
    }

    ServicioIngresoCorreo(RepositorioUsuarios usuarios, ServicioVerificacionesCorreo verificaciones,
                          RepositorioVetosCuenta vetos) {
        this.usuarios = usuarios;
        this.verificaciones = verificaciones;
        this.vetos = vetos;
    }

    @Transactional
    Inicio iniciar(Authentication autenticacion, UUID anterior) {
        if (!(autenticacion.getPrincipal() instanceof UsuarioAutenticado principal)) { throw ExcepcionOperacion.prohibido(); }
        var usuario = usuarios.buscarBloqueado(principal.getIdentificador()).filter(principal::correspondeA)
                .orElseThrow(ExcepcionOperacion::prohibido);
        OffsetDateTime ahora = OffsetDateTime.now();
        if (usuario.estaVetado(ahora)) {
            String mensaje = vetos.findFirstByIdCuentaAndLevantadoEnIsNullAndVenceEnAfterOrderByIdVetoDesc(usuario.getIdUsuario(), ahora)
                    .map(VetoCuenta::mensaje).orElseGet(() -> "Tu cuenta tiene un veto hasta el "
                            + VetoCuenta.fechaVisible(usuario.getVetadoHasta()) + " (hora de Lima).");
            throw new AccesoVetado(mensaje);
        }
        if (!usuario.isDosPasos()) { return new Inicio(false, null); }
        if (!usuario.isCorreoVerificado()) { throw ExcepcionOperacion.prohibido(); }
        return new Inicio(true, verificaciones.iniciarIngreso(usuario, anterior));
    }

    @Transactional
    Emision reenviar(UUID intento) { return verificaciones.reenviar(intento, bloquearCuenta(intento), INGRESO); }

    @Transactional(noRollbackFor = CodigoInvalido.class)
    Authentication confirmar(UUID intento, String codigo) {
        var usuario = bloquearCuenta(intento);
        verificaciones.consumir(intento, usuario, INGRESO, codigo, null);
        var principal = new UsuarioAutenticado(usuario, true);
        principal.eraseCredentials();
        return UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities());
    }

    @Transactional(readOnly = true)
    boolean pendiente(UUID id) {
        if (id == null) { return false; }
        try {
            return usuarios.findById(verificaciones.cuenta(id)).filter(this::puedeCompletarIngreso)
                    .map(usuario -> verificaciones.consultar(id, usuario)).filter(intento -> intento.finalidad() == INGRESO).isPresent();
        } catch (CodigoInvalido excepcion) {
            return false;
        }
    }

    private Usuario bloquearCuenta(UUID intento) {
        return usuarios.buscarBloqueado(verificaciones.cuenta(intento)).filter(this::puedeCompletarIngreso)
                .orElseThrow(verificaciones::sinIntento);
    }

    private boolean puedeCompletarIngreso(Usuario usuario) {
        return usuario.isDosPasos() && usuario.accesoDisponible(OffsetDateTime.now());
    }
}
