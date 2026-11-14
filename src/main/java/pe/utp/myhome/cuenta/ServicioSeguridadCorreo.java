package pe.utp.myhome.cuenta;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.EnumSet;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.Validaciones;
import pe.utp.myhome.cuenta.ServicioVerificacionesCorreo.CodigoInvalido;
import pe.utp.myhome.cuenta.ServicioVerificacionesCorreo.Emision;
import pe.utp.myhome.cuenta.VerificacionCorreo.Finalidad;
import pe.utp.myhome.seguridad.ServicioSesion;
import static pe.utp.myhome.cuenta.VerificacionCorreo.Finalidad.*;

@Service
class ServicioSeguridadCorreo {
    private static final EnumSet<Finalidad> OPERACIONES = EnumSet.of(VERIFICAR_CORREO, ACTIVAR, DESACTIVAR, AUTORIZAR_CAMBIO, CAMBIAR_CORREO);
    private final ServicioSesion sesiones;
    private final ServicioVerificacionesCorreo verificaciones;
    private final RepositorioUsuarios usuarios;
    private final Clock reloj;

    record Pendiente(String asunto, String destino, String objetivo) { }
    record Decision(String mensaje, Emision siguiente, boolean cerrarSesion) { }

    ServicioSeguridadCorreo(ServicioSesion sesiones, ServicioVerificacionesCorreo verificaciones,
                            RepositorioUsuarios usuarios, @Qualifier("relojCorreo") Clock reloj) {
        this.sesiones = sesiones;
        this.verificaciones = verificaciones;
        this.usuarios = usuarios;
        this.reloj = reloj;
    }

    @Transactional
    Emision iniciar(UUID anterior, String accion, String contrasena, String correoNuevo) {
        var usuario = sesiones.bloquearUsuario();
        sesiones.comprobarContrasena(usuario, contrasena);
        String correoActual = usuario.getCorreo();
        return switch (accion) {
            case "verificar" -> {
                if (usuario.isCorreoVerificado()) { throw ExcepcionOperacion.conflicto("Tu correo ya está confirmado."); }
                yield verificaciones.iniciar(usuario, anterior, VERIFICAR_CORREO, correoActual, null);
            }
            case "activar" -> {
                if (!usuario.isCorreoVerificado() || usuario.isDosPasos()) {
                    throw ExcepcionOperacion.conflicto("Confirma tu correo antes de activar la verificación en dos pasos.");
                }
                yield verificaciones.iniciar(usuario, anterior, ACTIVAR, correoActual, null);
            }
            case "desactivar" -> {
                if (!usuario.isDosPasos()) { throw ExcepcionOperacion.conflicto("Los dos pasos ya están desactivados."); }
                yield verificaciones.iniciar(usuario, anterior, DESACTIVAR, correoActual, null);
            }
            case "cambiar" -> {
                String nuevo = correoDistintoYLibre(usuario, correoNuevo);
                yield usuario.isDosPasos() ? verificaciones.iniciar(usuario, anterior, AUTORIZAR_CAMBIO, correoActual, nuevo)
                        : verificaciones.iniciar(usuario, anterior, CAMBIAR_CORREO, nuevo, nuevo);
            }
            default -> throw ExcepcionOperacion.datosInvalidos("Selecciona una operación de seguridad válida.");
        };
    }

    @Transactional(readOnly = true)
    Pendiente pendiente(UUID id) {
        var intento = verificaciones.consultar(id, sesiones.exigirUsuario());
        return intento == null || !OPERACIONES.contains(intento.finalidad()) ? null
                : new Pendiente(intento.finalidad().asunto(), intento.destino(), intento.objetivo());
    }

    @Transactional
    Emision reenviar(UUID id) {
        var usuario = sesiones.bloquearUsuario();
        var intento = exigirPendiente(id, usuario);
        return verificaciones.reenviar(id, usuario, intento.finalidad());
    }

    @Transactional(noRollbackFor = CodigoInvalido.class)
    Decision confirmar(UUID id, String codigo) {
        var usuario = sesiones.bloquearUsuario();
        var pendiente = exigirPendiente(id, usuario);
        var intento = verificaciones.consumir(id, usuario, pendiente.finalidad(), codigo, pendiente.objetivo());
        return switch (intento.finalidad()) {
            case VERIFICAR_CORREO -> {
                usuario.verificarCorreo(OffsetDateTime.now(reloj));
                yield new Decision("Tu correo está confirmado.", null, false);
            }
            case ACTIVAR, DESACTIVAR -> {
                boolean activar = intento.finalidad() == ACTIVAR;
                usuario.configurarDosPasos(activar);
                yield new Decision(activar ? "Verificación en dos pasos activada. Inicia sesión de nuevo."
                        : "Verificación en dos pasos desactivada. Inicia sesión de nuevo.", null, true);
            }
            case AUTORIZAR_CAMBIO -> {
                String nuevo = correoDistintoYLibre(usuario, intento.objetivo());
                yield new Decision("Confirma ahora el código que enviamos a tu nuevo correo.",
                        verificaciones.iniciar(usuario, null, CAMBIAR_CORREO, nuevo, nuevo), false);
            }
            case CAMBIAR_CORREO -> {
                String nuevo = correoDistintoYLibre(usuario, intento.objetivo());
                usuario.cambiarCorreoVerificado(nuevo, OffsetDateTime.now(reloj));
                usuarios.saveAndFlush(usuario);
                yield new Decision("Correo actualizado. Inicia sesión con tu nueva dirección.", null, true);
            }
            default -> throw verificaciones.sinIntento();
        };
    }

    private VerificacionCorreo exigirPendiente(UUID id, Usuario usuario) {
        var pendiente = verificaciones.consultar(id, usuario);
        if (pendiente == null || !OPERACIONES.contains(pendiente.finalidad())) { throw verificaciones.sinIntento(); }
        return pendiente;
    }

    private String correoDistintoYLibre(Usuario usuario, String correo) {
        String nuevo = Validaciones.correo(correo);
        if (nuevo.equals(usuario.getCorreo()) || usuarios.buscarPorCorreo(nuevo).isPresent()) {
            throw ExcepcionOperacion.conflicto("Escribe una dirección de correo distinta y disponible.");
        }
        return nuevo;
    }
}
