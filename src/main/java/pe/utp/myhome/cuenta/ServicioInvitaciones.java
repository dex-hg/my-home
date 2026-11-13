package pe.utp.myhome.cuenta;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.Validaciones;
import pe.utp.myhome.seguridad.ServicioSesion;

@Service
public class ServicioInvitaciones {
    private static final SecureRandom ALEATORIO = new SecureRandom();
    private final RepositorioInvitaciones invitaciones;
    private final RepositorioUsuarios usuarios;
    private final ServicioCuenta cuentas;
    private final ServicioSesion sesiones;

    public record InvitacionCreada(String correo, String token) { }

    public ServicioInvitaciones(RepositorioInvitaciones invitaciones, RepositorioUsuarios usuarios,
                                ServicioCuenta cuentas, ServicioSesion sesiones) {
        this.invitaciones = invitaciones;
        this.usuarios = usuarios;
        this.cuentas = cuentas;
        this.sesiones = sesiones;
    }

    @Transactional
    public InvitacionCreada crear(String correo, String contrasenaActual) {
        String normalizado = Validaciones.correo(correo);
        var administrador = sesiones.confirmarAdministrador(contrasenaActual);
        if (usuarios.buscarPorCorreo(normalizado).isPresent()) {
            throw ExcepcionOperacion.conflicto("Ese correo ya tiene una cuenta. Usa otro correo para la invitación.");
        }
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
        sesiones.exigirRol("ADMIN");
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
        var invitacion = invitaciones.buscarBloqueada(huella(token)).orElseThrow(this::enlaceInvalido);
        comprobar(invitacion);
        cuentas.crearCuenta(invitacion.getCorreo(), dni, claveValida, "ADMIN");
        OffsetDateTime ahora = OffsetDateTime.now();
        if (!invitacion.vigente(ahora)) { throw enlaceInvalido(); }
        invitacion.setUsadaEn(ahora);
    }

    @Transactional
    public void revocar(Long identificador, String contrasenaActual) {
        Validaciones.identificador(identificador);
        sesiones.confirmarAdministrador(contrasenaActual);
        var invitacion = invitaciones.buscarBloqueadaPorId(identificador).orElseThrow(ExcepcionOperacion::noEncontrado);
        OffsetDateTime ahora = OffsetDateTime.now();
        if (!invitacion.vigente(ahora)) {
            throw ExcepcionOperacion.conflicto("El enlace ya no está pendiente de activación.");
        }
        invitacion.setRevocadaEn(ahora);
    }

    private void comprobar(InvitacionAdministrativa invitacion) {
        boolean creadorValido = usuarios.findById(invitacion.getIdCreador())
                .filter(usuario -> "ADMIN".equals(usuario.getRol()) && "ACTIVO".equals(usuario.getEstadoCuenta())).isPresent();
        if (!invitacion.vigente(OffsetDateTime.now()) || !creadorValido) { throw enlaceInvalido(); }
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
