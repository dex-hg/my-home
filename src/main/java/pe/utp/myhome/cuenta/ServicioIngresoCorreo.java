package pe.utp.myhome.cuenta;

import java.util.UUID;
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

    record Inicio(boolean requiereCodigo, Emision emision) { }

    ServicioIngresoCorreo(RepositorioUsuarios usuarios, ServicioVerificacionesCorreo verificaciones) {
        this.usuarios = usuarios;
        this.verificaciones = verificaciones;
    }

    @Transactional
    Inicio iniciar(Authentication autenticacion, UUID anterior) {
        if (!(autenticacion.getPrincipal() instanceof UsuarioAutenticado principal)) { throw ExcepcionOperacion.prohibido(); }
        var usuario = usuarios.buscarBloqueado(principal.getIdentificador()).filter(principal::correspondeA)
                .orElseThrow(ExcepcionOperacion::prohibido);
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
            return usuarios.findById(verificaciones.cuenta(id)).filter(Usuario::isDosPasos)
                    .map(usuario -> verificaciones.consultar(id, usuario)).filter(intento -> intento.finalidad() == INGRESO).isPresent();
        } catch (CodigoInvalido excepcion) {
            return false;
        }
    }

    private Usuario bloquearCuenta(UUID intento) {
        return usuarios.buscarBloqueado(verificaciones.cuenta(intento)).filter(Usuario::isDosPasos)
                .orElseThrow(verificaciones::sinIntento);
    }
}
