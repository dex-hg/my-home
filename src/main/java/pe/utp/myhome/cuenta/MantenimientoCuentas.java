package pe.utp.myhome.cuenta;

import java.time.OffsetDateTime;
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

/** Herramienta de primera instalación y recuperación, ejecutada sin servidor HTTP. */
@Component
@Profile("mantenimiento")
public class MantenimientoCuentas implements ApplicationRunner {
    private static final Logger REGISTRO = LoggerFactory.getLogger(MantenimientoCuentas.class);
    private final RepositorioUsuarios usuarios;
    private final RepositorioRoles roles;
    private final PasswordEncoder codificador;
    private final ServicioCuenta cuentas;
    private final ConfigurableApplicationContext contexto;
    @Value("${MYHOME_CUENTA_ACCION:restablecer}") private String accion;
    @Value("${MYHOME_CUENTA_CORREO:}") private String correo;
    @Value("${MYHOME_CUENTA_CLAVE:}") private String contrasena;
    @Value("${MYHOME_CUENTA_DNI:}") private String dni;
    @Value("${MYHOME_CUENTA_ID:0}") private Long idCuenta;

    public MantenimientoCuentas(RepositorioUsuarios usuarios, RepositorioRoles roles,
                               PasswordEncoder codificador, ServicioCuenta cuentas, ConfigurableApplicationContext contexto) {
        this.usuarios = usuarios;
        this.roles = roles;
        this.codificador = codificador;
        this.cuentas = cuentas;
        this.contexto = contexto;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments argumentos) {
        if (contexto instanceof WebServerApplicationContext) {
            throw new IllegalStateException("Mantenimiento exige --spring.main.web-application-type=none.");
        }
        try {
            if ("crear-admin".equals(accion)) {
                cuentas.crearCuenta(correo, dni, contrasena, "ADMIN");
            } else if ("designar-principal".equals(accion)) {
                designarPrincipal();
            } else {
                actualizarCuentaExistente();
            }
        } finally {
            contrasena = null;
        }
        REGISTRO.info("Operación de cuenta completada sin publicar credenciales.");
    }

    private void designarPrincipal() {
        Validaciones.identificador(idCuenta);
        var usuario = usuarios.buscarBloqueado(idCuenta).orElseThrow(ExcepcionOperacion::noEncontrado);
        if (usuario.isAdministradorPrincipal()) { return; }
        if (!"ADMIN".equals(usuario.getRol()) || !usuario.accesoDisponible(OffsetDateTime.now())
                || usuarios.existsByAdministradorPrincipalTrue()) {
            throw ExcepcionOperacion.conflicto("Se necesita una cuenta administrativa activa y una instalación sin administrador principal.");
        }
        usuario.designarPrincipal();
    }

    private void actualizarCuentaExistente() {
        String correoNormalizado = Validaciones.correo(correo);
        String hash = codificador.encode(Validaciones.contrasena(contrasena));
        switch (accion) {
            case "recuperar-admin" -> {
                int actualizadas = usuarios.recuperarAdministradorPendiente(correoNormalizado,
                        roles.buscarIdentificador("ADMIN"), hash);
                if (actualizadas != 1) {
                    throw ExcepcionOperacion.conflicto("La cuenta indicada no es un administrador pendiente de restablecimiento.");
                }
            }
            case "restablecer" -> {
                Usuario usuario = usuarios.buscarPorCorreo(correoNormalizado).orElseThrow(ExcepcionOperacion::noEncontrado);
                usuario.setContrasenaHash(hash);
                usuario.renovarAcceso();
                usuario.setEstadoCuenta("ACTIVO");
                usuarios.saveAndFlush(usuario);
            }
            default -> throw ExcepcionOperacion.datosInvalidos("La acción de mantenimiento no está permitida.");
        }
    }

    @EventListener(ApplicationReadyEvent.class)
    public void cerrar() { contexto.close(); }
}
