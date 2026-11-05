package pe.utp.myhome.cuenta;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.Validaciones;
import pe.utp.myhome.model.Usuario;
import pe.utp.myhome.repository.UsuarioRepository;

/** Herramienta local explícita. Nunca expone altas administrativas por HTTP. */
@Component
@Profile("mantenimiento")
public class MantenimientoCuentas implements ApplicationRunner {
    private static final Logger REGISTRO = LoggerFactory.getLogger(MantenimientoCuentas.class);
    private final UsuarioRepository usuarios;
    private final RepositorioRoles roles;
    private final PasswordEncoder codificador;
    private final ConfigurableApplicationContext contexto;
    @Value("${MYHOME_CUENTA_ACCION:restablecer}") private String accion;
    @Value("${MYHOME_CUENTA_CORREO:}") private String correo;
    @Value("${MYHOME_CUENTA_CLAVE:}") private String contrasena;
    @Value("${MYHOME_CUENTA_NOMBRE:}") private String nombre;
    @Value("${MYHOME_CUENTA_DNI:}") private String dni;

    public MantenimientoCuentas(UsuarioRepository usuarios, RepositorioRoles roles,
                               PasswordEncoder codificador, ConfigurableApplicationContext contexto) {
        this.usuarios = usuarios;
        this.roles = roles;
        this.codificador = codificador;
        this.contexto = contexto;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments argumentos) {
        if (contexto instanceof WebServerApplicationContext) {
            throw new IllegalStateException("Mantenimiento exige --spring.main.web-application-type=none.");
        }
        String correoNormalizado = Validaciones.correo(correo);
        String claveValidada = Validaciones.contrasena(contrasena);
        Usuario usuario;
        if ("crear-admin".equals(accion)) {
            if (usuarios.buscarPorCorreo(correoNormalizado).isPresent()) {
                throw ExcepcionOperacion.conflicto("La cuenta ya existe; utiliza restablecer.");
            }
            if (dni == null || !dni.matches("[0-9]{8}") || usuarios.existeDni(dni)) {
                throw ExcepcionOperacion.datosInvalidos("El DNI no es válido o ya está registrado.");
            }
            usuario = new Usuario();
            usuario.setCorreo(correoNormalizado);
            usuario.setNombreCompleto(Validaciones.texto(nombre, 3, 150, "nombre"));
            usuario.setDni(dni);
            usuario.setRol("ADMIN");
            usuario.setIdRol(roles.buscarIdentificador("ADMIN"));
        } else if ("restablecer".equals(accion)) {
            usuario = usuarios.buscarPorCorreo(correoNormalizado).orElseThrow(ExcepcionOperacion::noEncontrado);
        } else {
            throw ExcepcionOperacion.datosInvalidos("La acción de mantenimiento no está permitida.");
        }
        usuario.setContrasenaHash(codificador.encode(claveValidada));
        usuario.setEstadoCuenta("ACTIVO");
        usuarios.saveAndFlush(usuario);
        contrasena = null;
        REGISTRO.info("Operación de cuenta completada sin publicar credenciales.");
    }

    @EventListener(ApplicationReadyEvent.class)
    public void cerrar() { contexto.close(); }
}
