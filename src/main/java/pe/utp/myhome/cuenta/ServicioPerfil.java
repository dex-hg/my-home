package pe.utp.myhome.cuenta;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.Validaciones;
import pe.utp.myhome.seguridad.ServicioSesion;

@Service
public class ServicioPerfil {
    private final RepositorioUsuarios usuarios;
    private final PasswordEncoder codificador;
    private final ServicioSesion sesiones;

    public ServicioPerfil(RepositorioUsuarios usuarios, PasswordEncoder codificador, ServicioSesion sesiones) {
        this.usuarios = usuarios;
        this.codificador = codificador;
        this.sesiones = sesiones;
    }

    @Transactional
    public void actualizarTelefono(String telefono) {
        Long cuenta = sesiones.exigirUsuario().getIdUsuario();
        String numero = telefono == null ? "" : telefono.strip();
        if (!numero.isEmpty() && !numero.matches("[0-9]{9}")) {
            throw ExcepcionOperacion.datosInvalidos("Escribe un teléfono de 9 dígitos o deja el campo vacío.");
        }
        var usuario = usuarios.buscarBloqueado(cuenta).orElseThrow(ExcepcionOperacion::prohibido);
        usuario.setTelefono(numero);
        usuarios.saveAndFlush(usuario);
    }

    @Transactional
    public void cambiarContrasena(String actual, String nueva, String confirmacion) {
        Long cuenta = sesiones.exigirUsuario().getIdUsuario();
        String claveNueva = Validaciones.contrasena(nueva);
        Validaciones.contrasena(actual);
        if (!claveNueva.equals(confirmacion)) {
            throw ExcepcionOperacion.datosInvalidos("Las contraseñas nuevas no coinciden.");
        }
        var usuario = usuarios.buscarBloqueado(cuenta).orElseThrow(ExcepcionOperacion::prohibido);
        if (!codificador.matches(actual, usuario.getContrasenaHash())) {
            throw ExcepcionOperacion.datosInvalidos("La contraseña actual no es correcta.");
        }
        if (codificador.matches(claveNueva, usuario.getContrasenaHash())) {
            throw ExcepcionOperacion.datosInvalidos("Elige una contraseña diferente de la actual.");
        }
        usuario.setContrasenaHash(codificador.encode(claveNueva));
        usuarios.saveAndFlush(usuario);
    }
}
