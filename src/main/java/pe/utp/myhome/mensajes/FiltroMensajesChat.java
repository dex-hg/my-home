package pe.utp.myhome.mensajes;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

@Component
class FiltroMensajesChat {
    private static final String CARACTERES_DE_PALABRA = "\\p{L}\\p{Nd}";
    private static final String ENTRE_PALABRAS = "[^" + CARACTERES_DE_PALABRA + "]{1,12}?";
    private static final Pattern PAUSAS_LARGAS = Pattern.compile("[^" + CARACTERES_DE_PALABRA + "]{13,}");
    private static final Pattern MARCAS = Pattern.compile("[\\p{M}\\p{Cf}]+");
    private static final String ENTRE_LETRAS = "[._*·-]{0,2}+";
    private static final String DELETREO = "[\\p{Zs}\\t._*·-]{1,4}+";
    private static final String ASTERISCOS = "\\*{1,3}+";
    private static final Map<Integer, String> VARIANTES_DE_LETRAS = Map.ofEntries(
            Map.entry((int) 'a', "[a4@]"),
            Map.entry((int) 'b', "[b8]"),
            Map.entry((int) 'e', "[e3]"),
            Map.entry((int) 'g', "[g69]"),
            Map.entry((int) 'i', "[i1!|]"),
            Map.entry((int) 'l', "[l1|]"),
            Map.entry((int) 'o', "[o0]"),
            Map.entry((int) 's', "[s5$]"),
            Map.entry((int) 't', "[t7+]"),
            Map.entry((int) 'z', "[z2]"));
    private static final Pattern ATAQUES = compilarAtaques();
    private static final Pattern CENSURADAS = delimitar("p" + ASTERISCOS + "t" + alternativas(Stream.of("a", "as", "o", "os"))
            + "|m" + ASTERISCOS + alternativas(Stream.of("erda", "erdas"))
            + "|m" + variantesDeLetra('i') + ASTERISCOS + alternativas(Stream.of("rda", "rdas")));
    private final Pattern diccionario;

    FiltroMensajesChat() throws IOException {
        var recurso = new ClassPathResource("moderacion/es-chat.txt");
        try (var lector = new BufferedReader(new InputStreamReader(recurso.getInputStream(), StandardCharsets.UTF_8))) {
            List<String> expresiones = lector.lines().map(String::strip)
                    .filter(linea -> !linea.isEmpty() && !linea.startsWith("#")).map(FiltroMensajesChat::normalizar)
                    .filter(linea -> !linea.isEmpty()).distinct().toList();
            if (expresiones.isEmpty()) {
                throw new IllegalStateException("El diccionario español del chat está vacío.");
            }
            diccionario = delimitar(alternativas(expresiones.stream()));
        }
    }

    boolean bloquea(String contenido) {
        String normalizado = PAUSAS_LARGAS.matcher(normalizar(contenido)).replaceAll(" ");
        return coincideConLetras(diccionario, normalizado) || coincideConLetras(CENSURADAS, normalizado)
                || coincideConLetras(ATAQUES, normalizado);
    }

    private static boolean coincideConLetras(Pattern patron, String texto) {
        var coincidencia = patron.matcher(texto);
        while (coincidencia.find()) {
            if (coincidencia.group().codePoints().anyMatch(Character::isLetter)) { return true; }
        }
        return false;
    }

    private static Pattern compilarAtaques() {
        String grupos = alternativas(Stream.of("inmigrantes", "extranjeros", "extranjeras", "indígenas",
                "afrodescendientes", "negros", "negras", "afroperuanos", "afroperuanas", "venezolanos", "venezolanas",
                "colombianos", "colombianas", "peruanos", "peruanas", "judío", "judíos", "musulmán", "musulmanes",
                "cristianos", "cristianas", "gitanos", "gitanas", "gay", "gays", "lesbiana", "lesbianas", "homosexual",
                "homosexuales", "personas negras", "personas trans", "personas con discapacidad", "personas lgbt", "personas lgbtq"));
        String amenazas = alternativas(Stream.of("hay que matar", "hay que exterminar", "hay que eliminar",
                "maten", "exterminen", "muerte", "odio")) + ENTRE_PALABRAS + variantesDeLetra('a') + ENTRE_PALABRAS
                + prefijoOpcional("todo", "toda", "todos", "todas") + prefijoOpcional("lo", "la", "los", "las") + grupos;
        String ataques = grupos + ENTRE_PALABRAS + alternativas(Stream.of("son basura", "son inferiores",
                "son una plaga", "no merecen vivir", "deberían morir"));
        return delimitar(amenazas + "|" + ataques);
    }

    private static String prefijoOpcional(String... palabras) {
        return "(?:" + alternativas(Stream.of(palabras)) + ENTRE_PALABRAS + ")?";
    }

    private static Pattern delimitar(String expresion) {
        return Pattern.compile("(?<![" + CARACTERES_DE_PALABRA + "])(?:" + expresion + ")(?![" + CARACTERES_DE_PALABRA + "])");
    }

    private static String alternativas(Stream<String> expresiones) {
        return expresiones.map(FiltroMensajesChat::patronDeExpresion).collect(Collectors.joining("|", "(?:", ")"));
    }

    private static String patronDeExpresion(String expresion) {
        return Stream.of(normalizar(expresion).split(" ")).map(FiltroMensajesChat::patronDePalabra)
                .collect(Collectors.joining(ENTRE_PALABRAS));
    }

    private static String patronDePalabra(String palabra) {
        List<String> letras = palabra.codePoints().mapToObj(FiltroMensajesChat::variantesDeLetra).toList();
        String continua = String.join(ENTRE_LETRAS, letras);
        if (letras.size() < 4) { return continua; }
        return "(?:" + continua + "|" + String.join(DELETREO, letras) + ")";
    }

    private static String variantesDeLetra(int letra) {
        String variantes = VARIANTES_DE_LETRAS.get(letra);
        return variantes == null ? Pattern.quote(Character.toString(letra)) : variantes;
    }

    private static String normalizar(String valor) {
        String compatible = Normalizer.normalize(valor, Normalizer.Form.NFKD).toLowerCase(Locale.ROOT);
        return MARCAS.matcher(compatible.replace("n\u0303", "ñ")).replaceAll("");
    }
}
