package pe.utp.myhome.cuenta;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import org.springframework.security.crypto.password.PasswordEncoder;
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
    private final RepositorioRoles roles;
    private final PasswordEncoder codificador;
    private final ServicioSesion sesiones;

    public record InvitacionCreada(String correo, String token) { }

    public ServicioInvitaciones(RepositorioInvitaciones invitaciones, RepositorioUsuarios usuarios,
                                RepositorioRoles roles, PasswordEncoder codificador, ServicioSesion sesiones) {
        this.invitaciones = invitaciones;
        this.usuarios = usuarios;
        this.roles = roles;
        this.codificador = codificador;
        this.sesiones = sesiones;
    }

    @Transactional
    public InvitacionCreada crear(String correo) {
        var administrador = sesiones.exigirRol("ADMIN");
        String normalizado = Validaciones.correo(correo);
        usuarios.buscarBloqueado(administrador.getIdUsuario()).orElseThrow(ExcepcionOperacion::prohibido);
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
    public void activar(String token, String nombre, String dni, String clave, String confirmacion) {
        String nombreValido = Validaciones.texto(nombre, 3, 150, "nombre completo");
        String dniValido = Validaciones.texto(dni, 8, 8, "DNI");
        if (!dniValido.matches("[0-9]{8}")) {
            throw ExcepcionOperacion.datosInvalidos("El DNI debe contener ocho dígitos.");
        }
        String claveValida = Validaciones.contrasena(clave);
        if (!claveValida.equals(confirmacion)) {
            throw ExcepcionOperacion.datosInvalidos("Las contraseñas no coinciden.");
        }
        var invitacion = invitaciones.buscarBloqueada(huella(token)).orElseThrow(this::enlaceInvalido);
        comprobar(invitacion);
        if (usuarios.buscarPorCorreo(invitacion.getCorreo()).isPresent() || usuarios.existeDni(dniValido)) {
            throw ExcepcionOperacion.conflicto("El correo o DNI ya tiene una cuenta.");
        }
        Usuario nuevo = new Usuario();
        nuevo.setNombreCompleto(nombreValido);
        nuevo.setCorreo(invitacion.getCorreo());
        nuevo.setDni(dniValido);
        nuevo.setRol("ADMIN");
        nuevo.setIdRol(roles.buscarIdentificador("ADMIN"));
        nuevo.setContrasenaHash(codificador.encode(claveValida));
        usuarios.saveAndFlush(nuevo);
        invitacion.setUsadaEn(OffsetDateTime.now());
        invitaciones.saveAndFlush(invitacion);
    }

    @Transactional
    public void revocar(Long identificador) {
        sesiones.exigirRol("ADMIN");
        Validaciones.identificador(identificador);
        var invitacion = invitaciones.buscarBloqueadaPorId(identificador).orElseThrow(ExcepcionOperacion::noEncontrado);
        if (invitacion.getUsadaEn() == null && invitacion.getRevocadaEn() == null) {
            invitacion.setRevocadaEn(OffsetDateTime.now());
        }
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
