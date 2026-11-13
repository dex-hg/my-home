package pe.utp.myhome.cuenta;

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
        String rol = Validaciones.opcion(datos.rol(), Set.of("INQUILINO", "PROPIETARIO"), "rol");
        return crearCuenta(datos.correo(), datos.dni(), datos.contrasena(), rol);
    }

    Usuario crearCuenta(String correo, String dni, String contrasena, String rol) {
        String correoValido = Validaciones.correo(correo);
        String clave = Validaciones.contrasena(contrasena);
        String dniValido = dni == null ? "" : dni.strip();
        if (!dniValido.matches("[0-9]{8}")) {
            throw ExcepcionOperacion.datosInvalidos("El DNI debe contener ocho dígitos.");
        }
        if (usuarios.buscarPorCorreo(correoValido).isPresent() || usuarios.existeDni(dniValido)) {
            throw ExcepcionOperacion.conflicto("El correo o DNI ya se encuentra registrado.");
        }
        String nombre = verificadorDni.consultarNombre(dniValido);

        Usuario nuevo = new Usuario();
        nuevo.setNombreCompleto(nombre);
        nuevo.setCorreo(correoValido);
        nuevo.setDni(dniValido);
        nuevo.setRol(rol);
        nuevo.setIdRol(roles.buscarIdentificador(rol));
        nuevo.setContrasenaHash(codificador.encode(clave));
        return usuarios.saveAndFlush(nuevo);
    }
}
