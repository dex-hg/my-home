package pe.utp.myhome.cuenta;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
class CodigosCorreo {
    private static final String ALGORITMO = "HmacSHA256";
    private static final String FORMATO_CLAVE = "myhome.correo.clave-codigos (MYHOME_CORREO_CLAVE_CODIGOS) "
            + "requiere al menos 32 bytes aleatorios en Base64. Consulta config/README.md para generar la clave.";
    private final SecureRandom aleatorio = new SecureRandom();
    private final SecretKeySpec clave;

    CodigosCorreo(@Value("${myhome.correo.clave-codigos:}") String configurada) {
        if (configurada.isBlank()) {
            clave = null;
        } else {
            byte[] bytes;
            try {
                bytes = Base64.getDecoder().decode(configurada.strip());
            } catch (IllegalArgumentException excepcion) {
                throw new IllegalArgumentException(FORMATO_CLAVE);
            }
            if (bytes.length < 32) { throw new IllegalArgumentException(FORMATO_CLAVE); }
            clave = new SecretKeySpec(bytes, ALGORITMO);
        }
    }

    boolean disponible() { return clave != null; }

    String generar() { return String.format(Locale.ROOT, "%06d", aleatorio.nextInt(1_000_000)); }

    String huella(UUID intento, String codigo) {
        try {
            Mac mac = Mac.getInstance(ALGORITMO);
            mac.init(clave);
            return HexFormat.of().formatHex(mac.doFinal((intento + ":" + codigo).getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException excepcion) {
            throw new IllegalStateException("No se pudo verificar el código de correo.", excepcion);
        }
    }

    boolean coincide(VerificacionCorreo intento, String codigo) {
        return clave != null && codigo != null && codigo.matches("[0-9]{6}")
                && intento.huella() != null
                && MessageDigest.isEqual(huella(intento.id(), codigo).getBytes(StandardCharsets.US_ASCII),
                        intento.huella().getBytes(StandardCharsets.US_ASCII));
    }
}
