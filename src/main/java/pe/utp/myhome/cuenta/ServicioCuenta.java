package pe.utp.myhome.cuenta;

import java.util.Set;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.Validaciones;
import pe.utp.myhome.model.Usuario;
import pe.utp.myhome.repository.UsuarioRepository;

@Service
public class ServicioCuenta {
    private final UsuarioRepository usuarios;
    private final RepositorioRoles roles;
    private final PasswordEncoder codificador;

    public ServicioCuenta(UsuarioRepository usuarios, RepositorioRoles roles, PasswordEncoder codificador) {
        this.usuarios = usuarios;
        this.roles = roles;
        this.codificador = codificador;
    }

    @Transactional
    public Usuario registrar(DatosRegistro datos) {
        String nombre = Validaciones.texto(datos.nombreCompleto(), 3, 150, "nombre completo");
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
