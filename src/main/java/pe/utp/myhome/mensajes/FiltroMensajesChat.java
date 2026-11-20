package pe.utp.myhome.mensajes;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

@Component
class FiltroMensajesChat {
    private static final Pattern MARCAS = Pattern.compile("[\\p{M}\\p{Cf}]+");
    private static final Pattern SEPARADORES = Pattern.compile("[^\\p{L}\\p{Nd}]+");
    private static final String GRUPOS = "(?:inmigrantes|extranjer[oa]s|indigenas|afrodescendientes|negr[oa]s|"
            + "afroperuan[oa]s|venezolan[oa]s|colombian[oa]s|peruan[oa]s|"
            + "judios?|musulman(?:es)?|cristian[oa]s|gitan[oa]s|gay(?:s)?|lesbianas?|"
            + "homosexuales?|personas (?:negras|trans|con discapacidad|lgbt(?:q)?))";
    private static final Pattern ATAQUES = Pattern.compile(
            "\\b(?:hay que (?:matar|exterminar|eliminar)|maten|exterminen|muerte|odio) a "
            + "(?:tod[oa]s? )?(?:l[oa]s? )?" + GRUPOS + "\\b"
            + "|\\b" + GRUPOS + " (?:son (?:basura|inferiores|una plaga)|no merecen vivir|deberian morir)\\b");
    private final List<String> expresiones;

    FiltroMensajesChat() throws IOException {
        var recurso = new ClassPathResource("moderacion/es-chat.txt");
        try (var lector = new BufferedReader(new InputStreamReader(recurso.getInputStream(), StandardCharsets.UTF_8))) {
            expresiones = lector.lines().map(String::strip)
                    .filter(linea -> !linea.isEmpty() && !linea.startsWith("#")).map(FiltroMensajesChat::normalizar)
                    .filter(linea -> !linea.isEmpty()).distinct().map(linea -> " " + linea + " ").toList();
        }
        if (expresiones.isEmpty()) {
            throw new IllegalStateException("El diccionario español del chat está vacío.");
        }
    }

    boolean bloquea(String contenido) {
        String normalizado = normalizar(contenido);
        String delimitado = " " + normalizado + " ";
        return expresiones.stream().anyMatch(delimitado::contains) || ATAQUES.matcher(normalizado).find();
    }

    private static String normalizar(String valor) {
        String compatible = Normalizer.normalize(valor, Normalizer.Form.NFKD).toLowerCase(Locale.ROOT);
        return SEPARADORES.matcher(MARCAS.matcher(compatible).replaceAll("")).replaceAll(" ").strip();
    }
}
