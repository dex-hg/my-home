package pe.utp.myhome.cuenta;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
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
public class ServicioInvitaciones {
    private static final SecureRandom ALEATORIO = new SecureRandom();
    private final RepositorioInvitaciones invitaciones;
    private final RepositorioUsuarios usuarios;
    private final ServicioCuenta cuentas;
    private final ServicioSesion sesiones;
    private final ServicioVerificacionesCorreo verificaciones;

    public record InvitacionCreada(String correo, String token) { }
    public record Operacion(InvitacionCreada creada, Emision codigo) { }
    record Pendiente(String asunto, String destino, String objetivo) { }

    public ServicioInvitaciones(RepositorioInvitaciones invitaciones, RepositorioUsuarios usuarios,
                                ServicioCuenta cuentas, ServicioSesion sesiones, ServicioVerificacionesCorreo verificaciones) {
        this.invitaciones = invitaciones;
        this.usuarios = usuarios;
        this.cuentas = cuentas;
        this.sesiones = sesiones;
        this.verificaciones = verificaciones;
    }

    @Transactional
    public Operacion crear(String correo, String contrasenaActual, UUID anterior) {
        String normalizado = Validaciones.correo(correo);
        var administrador = sesiones.confirmarPrincipal(contrasenaActual);
        if (administrador.isDosPasos()) {
            exigirCorreoLibre(normalizado);
            return new Operacion(null, verificaciones.iniciar(administrador, anterior, INVITAR, administrador.getCorreo(), normalizado));
        }
        return new Operacion(crearInvitacion(normalizado, administrador), null);
    }

    private void exigirCorreoLibre(String normalizado) {
        if (usuarios.buscarPorCorreo(normalizado).isPresent()) {
            throw ExcepcionOperacion.conflicto("Ese correo ya tiene una cuenta. Usa otro correo para la invitación.");
        }
    }

    private InvitacionCreada crearInvitacion(String normalizado, Usuario administrador) {
        exigirCorreoLibre(normalizado);
        OffsetDateTime ahora = OffsetDateTime.now();
        invitaciones.revocarPendientes(normalizado, ahora);
        byte[] bytes = new byte[32];
        ALEATORIO.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        var invitacion = new InvitacionAdministrativa();
        invitacion.setCorreo(normalizado);
        invitacion.setHashToken(huella(token));
        invitacion.setIdCreador(administrador.getIdUsuario());
        invitacion.setCreadaEn(ahora);
        invitacion.setVenceEn(ahora.plusHours(48));
        invitaciones.saveAndFlush(invitacion);
        return new InvitacionCreada(normalizado, token);
    }

    @Transactional(readOnly = true)
    public List<InvitacionAdministrativa> listar() {
        sesiones.exigirPrincipal();
        return invitaciones.listarRecientes(PageRequest.of(0, 20));
    }

    @Transactional(readOnly = true)
    public InvitacionAdministrativa consultar(String token) {
        var invitacion = invitaciones.buscarPorHuella(huella(token)).orElseThrow(this::enlaceInvalido);
        comprobar(invitacion);
        return invitacion;
    }

    @Transactional
    public void activar(String token, String dni, String clave, String confirmacion) {
        String claveValida = Validaciones.contrasena(clave);
        if (!claveValida.equals(confirmacion)) {
            throw ExcepcionOperacion.datosInvalidos("Las contraseñas no coinciden.");
        }
        String hash = huella(token);
        Long identificador = invitaciones.buscarCreadorPorHuella(hash).orElseThrow(this::enlaceInvalido);
        var creador = sesiones.bloquearCuenta(identificador);
        // Se adquiere el bloqueo de la cuenta antes que el de la invitación, como al revocarla.
        var invitacion = invitaciones.buscarBloqueada(hash).orElseThrow(this::enlaceInvalido);
        comprobar(invitacion, creador);
        cuentas.crearCuenta(invitacion.getCorreo(), dni, claveValida, "ADMIN");
        OffsetDateTime ahora = OffsetDateTime.now();
        if (!invitacion.vigente(ahora)) { throw enlaceInvalido(); }
        invitacion.setUsadaEn(ahora);
    }

    @Transactional
    public Operacion revocar(Long identificador, String contrasenaActual, UUID anterior) {
        Validaciones.identificador(identificador);
        var administrador = sesiones.confirmarPrincipal(contrasenaActual);
        if (administrador.isDosPasos()) {
            var existente = invitaciones.findById(identificador).orElseThrow(ExcepcionOperacion::noEncontrado);
            if (!existente.vigente(OffsetDateTime.now())) { throw noPendiente(); }
            return new Operacion(null, verificaciones.iniciar(administrador, anterior, REVOCAR, administrador.getCorreo(), identificador.toString()));
        }
        revocarInvitacion(identificador);
        return new Operacion(null, null);
    }

    private void revocarInvitacion(Long identificador) {
        var invitacion = invitaciones.buscarBloqueadaPorId(identificador).orElseThrow(ExcepcionOperacion::noEncontrado);
        OffsetDateTime ahora = OffsetDateTime.now();
        if (!invitacion.vigente(ahora)) { throw noPendiente(); }
        invitacion.setRevocadaEn(ahora);
    }

    @Transactional(readOnly = true)
    Pendiente pendiente(UUID id) {
        var intento = verificaciones.consultar(id, sesiones.exigirPrincipal());
        if (!esInvitacion(intento)) { return null; }
        String objetivo = intento.finalidad() == INVITAR ? intento.objetivo()
                : invitaciones.findById(Long.valueOf(intento.objetivo())).map(InvitacionAdministrativa::getCorreo).orElse(null);
        return objetivo == null ? null : new Pendiente(intento.finalidad().asunto(), intento.destino(), objetivo);
    }

    @Transactional
    Emision reenviar(UUID id) {
        var administrador = bloquearAdministrador();
        var intento = exigirPendiente(id, administrador);
        return verificaciones.reenviar(id, administrador, intento.finalidad());
    }

    @Transactional(noRollbackFor = CodigoInvalido.class)
    InvitacionCreada confirmar(UUID id, String codigo) {
        var administrador = bloquearAdministrador();
        var pendiente = exigirPendiente(id, administrador);
        var intento = verificaciones.consumir(id, administrador, pendiente.finalidad(), codigo, pendiente.objetivo());
        if (intento.finalidad() == INVITAR) { return crearInvitacion(intento.objetivo(), administrador); }
        revocarInvitacion(Long.valueOf(intento.objetivo()));
        return null;
    }

    private Usuario bloquearAdministrador() {
        var usuario = sesiones.bloquearUsuario();
        if (!usuario.isAdministradorPrincipal() || !usuario.isDosPasos()) { throw ExcepcionOperacion.prohibido(); }
        return usuario;
    }

    private VerificacionCorreo exigirPendiente(UUID id, Usuario administrador) {
        var pendiente = verificaciones.consultar(id, administrador);
        if (!esInvitacion(pendiente)) { throw verificaciones.sinIntento(); }
        return pendiente;
    }

    private boolean esInvitacion(VerificacionCorreo intento) {
        return intento != null && (intento.finalidad() == INVITAR || intento.finalidad() == REVOCAR);
    }

    private ExcepcionOperacion noPendiente() {
        return ExcepcionOperacion.conflicto("El enlace ya no está pendiente de activación.");
    }

    private void comprobar(InvitacionAdministrativa invitacion) {
        comprobar(invitacion, usuarios.findById(invitacion.getIdCreador()).orElse(null));
    }

    private void comprobar(InvitacionAdministrativa invitacion, Usuario creador) {
        OffsetDateTime ahora = OffsetDateTime.now();
        if (!invitacion.vigente(ahora) || creador == null || !"ADMIN".equals(creador.getRol())
                || !creador.accesoDisponible(ahora)) { throw enlaceInvalido(); }
    }

    private String huella(String token) {
        if (token == null || !token.matches("[A-Za-z0-9_-]{43}")) { throw enlaceInvalido(); }
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException excepcion) {
            throw new IllegalStateException("SHA-256 no está disponible.", excepcion);
        }
    }

    private ExcepcionOperacion enlaceInvalido() {
        return ExcepcionOperacion.datosInvalidos("La invitación no está disponible. Solicita un nuevo enlace al administrador.");
    }
}
