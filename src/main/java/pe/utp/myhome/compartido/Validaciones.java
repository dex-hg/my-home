package pe.utp.myhome.compartido;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;

public final class Validaciones {
    private Validaciones() { }

    public static String texto(String valor, int minimo, int maximo, String campo) {
        if (valor == null || valor.strip().length() < minimo || valor.strip().length() > maximo
                || valor.codePoints().anyMatch(caracter -> Character.isISOControl(caracter)
                    && caracter != '\n' && caracter != '\r' && caracter != '\t')) {
            throw ExcepcionOperacion.datosInvalidos("Revisa el campo " + campo + ".");
        }
        return valor.strip();
    }

    public static String correo(String valor) {
        String normalizado = texto(valor, 3, 120, "correo").toLowerCase(Locale.ROOT);
        if (!normalizado.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
            throw ExcepcionOperacion.datosInvalidos("Ingresa un correo válido.");
        }
        return normalizado;
    }

    public static String contrasena(String valor) {
        if (valor == null || valor.length() < 8 || valor.getBytes(StandardCharsets.UTF_8).length > 72
                || valor.isBlank()) {
            throw ExcepcionOperacion.datosInvalidos("La contraseña debe tener al menos 8 caracteres y hasta 72 bytes.");
        }
        return valor;
    }

    public static void confirmarContrasena(String contrasena, String confirmacion) {
        if (!contrasena.equals(confirmacion)) {
            throw ExcepcionOperacion.datosInvalidos("Las contraseñas nuevas no coinciden.");
        }
    }

    public static String opcion(String valor, Set<String> permitidas, String campo) {
        if (valor == null || !permitidas.contains(valor)) {
            throw ExcepcionOperacion.datosInvalidos("Selecciona una opción válida de " + campo + ".");
        }
        return valor;
    }

    public static void identificador(Long valor) {
        if (valor == null || valor <= 0) {
            throw ExcepcionOperacion.datosInvalidos("El identificador no es válido.");
        }
    }

    public static void numero(Integer valor, int minimo, int maximo, String campo) {
        if (valor == null || valor < minimo || valor > maximo) {
            throw ExcepcionOperacion.datosInvalidos("Revisa el campo " + campo + ".");
        }
    }
}
