package pe.utp.myhome.cuenta;

import java.io.Serializable;
import java.time.OffsetDateTime;
import java.util.Objects;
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

    record AltaPreparada(String correo, String dni, String rol, String contrasenaHash) implements Serializable {
        @Override public String toString() { return "AltaPreparada[contenido protegido]"; }
    }

    AltaPreparada prepararRegistro(DatosRegistro datos) {
        String rol = Validaciones.opcion(datos.rol(), Set.of("INQUILINO", "PROPIETARIO"), "rol");
        return prepararCuenta(datos.correo(), datos.dni(), datos.contrasena(), rol);
    }

    AltaPreparada prepararCuenta(String correo, String dni, String contrasena, String rol) {
        String correoValido = Validaciones.correo(correo);
        String clave = Validaciones.contrasena(contrasena);
        String dniValido = dni == null ? "" : dni.strip();
        if (!dniValido.matches("[0-9]{8}")) {
            throw ExcepcionOperacion.datosInvalidos("El DNI debe contener ocho dígitos.");
        }
        exigirDatosLibres(correoValido, dniValido);
        return new AltaPreparada(correoValido, dniValido, rol, codificador.encode(clave));
    }

    String consultarNombre(AltaPreparada datos) {
        exigirDatosLibres(datos.correo(), datos.dni());
        return verificadorDni.consultarNombre(datos.dni());
    }

    private void exigirDatosLibres(String correo, String dni) {
        if (usuarios.buscarPorCorreo(correo).isPresent() || usuarios.existeDni(dni)) {
            throw ExcepcionOperacion.conflicto("El correo o DNI ya se encuentra registrado.");
        }
    }

    Usuario crearCuenta(String correo, String dni, String contrasena, String rol) {
        var datos = prepararCuenta(correo, dni, contrasena, rol);
        return guardar(datos, verificadorDni.consultarNombre(datos.dni()), null);
    }

    Usuario crearVerificada(AltaPreparada datos, String nombre, OffsetDateTime verificadoEn) {
        exigirDatosLibres(datos.correo(), datos.dni());
        return guardar(datos, nombre, Objects.requireNonNull(verificadoEn));
    }

    private Usuario guardar(AltaPreparada datos, String nombre, OffsetDateTime verificadoEn) {
        Usuario nuevo = new Usuario();
        nuevo.setNombreCompleto(nombre);
        nuevo.setCorreo(datos.correo());
        nuevo.setDni(datos.dni());
        nuevo.setRol(datos.rol());
        nuevo.setIdRol(roles.buscarIdentificador(datos.rol()));
        nuevo.setContrasenaHash(datos.contrasenaHash());
        nuevo.verificarCorreo(verificadoEn);
        return usuarios.saveAndFlush(nuevo);
    }
}
