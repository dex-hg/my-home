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
