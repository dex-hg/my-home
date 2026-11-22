package pe.utp.myhome.cuenta;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.regex.Pattern;

final class TokensAcceso {
    private static final SecureRandom ALEATORIO = new SecureRandom();
    private static final Pattern FORMATO = Pattern.compile("[A-Za-z0-9_-]{43}");

    private TokensAcceso() { }

    static String generar() {
        byte[] bytes = new byte[32];
        ALEATORIO.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static boolean formatoValido(String token) {
        return token != null && token.length() == 43 && FORMATO.matcher(token).matches();
    }

    static String huella(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException excepcion) {
            throw new IllegalStateException("SHA-256 no está disponible.", excepcion);
        }
    }
}
