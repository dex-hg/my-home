package pe.utp.myhome.cuenta;

import java.util.Optional;
import java.util.Set;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.Validaciones;

@Service
public class ServicioCuenta {
    private final RepositorioUsuarios usuarios;
    private final RepositorioRoles roles;
    private final PasswordEncoder codificador;
    private final VerificadorDni verificadorDni;

    public ServicioCuenta(RepositorioUsuarios usuarios, RepositorioRoles roles, PasswordEncoder codificador,
                         VerificadorDni verificadorDni) {
        this.usuarios = usuarios;
        this.roles = roles;
        this.codificador = codificador;
        this.verificadorDni = verificadorDni;
    }

    public Usuario registrar(DatosRegistro datos) {
        String nombre = datos.nombreCompleto() == null ? null
                : Validaciones.texto(datos.nombreCompleto(), 3, 150, "nombre completo");
        String correo = Validaciones.correo(datos.correo());
        String clave = Validaciones.contrasena(datos.contrasena());
        String dni = Validaciones.texto(datos.dni(), 8, 8, "DNI");
        if (!dni.matches("[0-9]{8}")) {
            throw ExcepcionOperacion.datosInvalidos("El DNI debe contener ocho dígitos.");
        }
        String rol = Validaciones.opcion(datos.rol(), Set.of("INQUILINO", "PROPIETARIO"), "rol");
        if (usuarios.buscarPorCorreo(correo).isPresent() || usuarios.existeDni(dni)) {
            throw ExcepcionOperacion.conflicto("El correo o DNI ya se encuentra registrado.");
        }
        Optional<String> nombreDelDni = verificadorDni.consultarNombre(dni);
        if (nombre == null) {
            try {
                nombre = Validaciones.texto(nombreDelDni.orElse(null), 3, 150, "nombre completo");
            } catch (ExcepcionOperacion excepcion) {
                throw ExcepcionOperacion.datosInvalidos(
                        "No pudimos completar tu nombre con este DNI. Escríbelo para continuar.");
            }
        }

        Usuario nuevo = new Usuario();
        nuevo.setNombreCompleto(nombre);
        nuevo.setCorreo(correo);
        nuevo.setDni(dni);
        nuevo.setRol(rol);
        nuevo.setIdRol(roles.buscarIdentificador(rol));
        nuevo.setContrasenaHash(codificador.encode(clave));
        return usuarios.saveAndFlush(nuevo);
    }
}
