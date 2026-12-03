package pe.utp.myhome.archivos;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Component
public class LectorPartidaRegistral {
    public enum Campo { PARTIDA, TITULAR, DIRECCION, SUPERFICIE }
    public record Fragmento(Campo campo, String texto, int pagina) { }
    private static final JsonMapper JSON = JsonMapper.shared();
    private static final int MAXIMO_SALIDA = 8192;
    private static final String SEPARADOR = "\\s*(?:[:–-]\\s*|\\s+)";
    private static final String NUMERO_AREA = "(\\d{1,3}(?:,\\d{3}){1,2}\\.\\d{1,4}"
            + "|\\d{1,3}(?:\\.\\d{3}){1,2},\\d{1,4}|\\d{1,9}(?:[.,]\\d{1,4})?)";
    private static final String UNIDAD_AREA = "\\s*(?:m[2²]|metros cuadrados)";
    private static final Map<Campo, Pattern> PATRONES = Map.of(
            Campo.PARTIDA, patron("partida(?: (?:registral|electr[oó]nica))?(?:\\s+n[.°ºo]*\\s*)?" + SEPARADOR
                    + "([A-Z0-9]{5,18})(?:\\s.*)?"),
            Campo.TITULAR, patron("(?:titular(?:es)?(?: registral(?:es)?)?|propietario(?:s)?)" + SEPARADOR + "(.{3,200})"),
            Campo.DIRECCION, patron("(?:direcci[oó]n|ubicaci[oó]n) (?:del predio|del inmueble)" + SEPARADOR + "(.{8,200})"),
            Campo.SUPERFICIE, patron("(?:[aá]rea|superficie) (?:del predio|del inmueble)" + SEPARADOR
                    + NUMERO_AREA + UNIDAD_AREA + "(?:[.]|\\s.*)?"));
    private static final Pattern RUBRO = patron("rubro\\s*:\\s*(.+)");
    private static final Pattern RUBRO_DESCRIPCION = patron("descripci[oó]n del (?:predio|inmueble)");
    private static final Pattern DIRECCION_EN_DESCRIPCION = patron("(?:[A-Z]\\d{1,6}\\s*[-.–—:]\\s*)?"
            + "((?:(?:sub\\s*)?lote|predio|inmueble)\\b.{1,75}?\\b(?:ubicad[oa]|situad[oa])\\s+.{8,125})");
    private static final Pattern AREA_EN_DESCRIPCION = Pattern.compile("(?iu)(?:^|[.;]\\s+)(?:[aá]rea|superficie)"
            + "(?: (?:total|del predio|del inmueble))?\\s*:\\s*" + NUMERO_AREA + UNIDAD_AREA + "(?=$|[\\p{P}\\s])");
    private static final Pattern INICIO_ULTIMO_TITULAR = Pattern.compile("(?iU)\\b[úu]ltimo titular\\b");
    private static final Pattern ULTIMO_TITULAR = Pattern.compile("(?iU)\\b[úu]ltimo titular (?:de dominio|registral)"
            + "(?: que (?:aparece|figura) en los asientos de la partida(?: adjunta)?)?\\s*:\\s*(.{3,150})$");
    private static final Pattern DATO_AJENO = Pattern.compile(
            "(?iu)(?:\\b(?:D\\.?N\\.?I|RUC|tel[eé]fono|celular|e-?mail|correo(?: electr[oó]nico)?|domicilio personal)\\b|@)");

    public List<Fragmento> extraer(byte[] pdf) {
        if (pdf == null || pdf.length == 0 || pdf.length > ArchivosPreparados.MAXIMO_BYTES) { return List.of(); }
        Path entrada = null;
        Path salida = null;
        Process proceso = null;
        try {
            entrada = Files.createTempFile("myhome-partida-", ".pdf");
            salida = Files.createTempFile("myhome-cotejo-", ".json");
            Files.write(entrada, pdf);
            var ejecutor = ValidadorSustento.procesoPdf(entrada, LectorPartidaRegistral.class)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD);
            ejecutor.command().add(salida.toString());
            proceso = ejecutor.start();
            if (!ValidadorSustento.esperarProceso(proceso, LectorPartidaRegistral.class)
                    || proceso.exitValue() != 0 || Files.size(salida) > MAXIMO_SALIDA) {
                return List.of();
            }
            List<Fragmento> fragmentos = new ArrayList<>();
            for (JsonNode fila : JSON.readTree(Files.readAllBytes(salida))) {
                fragmentos.add(new Fragmento(Campo.valueOf(fila.path("campo").stringValue()),
                        fila.path("texto").stringValue(), fila.path("pagina").intValue()));
            }
            return List.copyOf(fragmentos);
        } catch (InterruptedException excepcion) {
            Thread.currentThread().interrupt();
            return List.of();
        } catch (IOException | RuntimeException excepcion) {
            return List.of();
        } finally {
            ValidadorSustento.limpiarProceso(proceso, entrada, salida);
        }
    }

    private static Pattern patron(String expresion) { return Pattern.compile("(?iu)^" + expresion + "$"); }

    public static String normalizar(String texto) {
        if (texto == null) { return ""; }
        return Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").strip();
    }

    public static String normalizarDireccion(String texto) {
        return normalizar(texto).replaceAll("\\bav\\b", "avenida").replaceAll("\\bjr\\b", "jiron")
                .replaceAll("\\b(?:nro|numero)\\b", " ").replaceAll("\\s+", " ").strip();
    }

    static String normalizarSuperficie(String texto) {
        int punto = texto.lastIndexOf('.');
        int coma = texto.lastIndexOf(',');
        String numero = texto;
        if (punto >= 0 && coma >= 0) {
            numero = punto > coma ? texto.replace(",", "") : texto.replace(".", "");
        }
        return new BigDecimal(numero.replace(',', '.')).stripTrailingZeros().toPlainString();
    }

    private static List<Fragmento> leer(Path archivo) throws IOException {
        var encontrados = new EnumMap<Campo, List<Fragmento>>(Campo.class);
        try (var documento = Loader.loadPDF(archivo.toFile())) {
            if (documento.isEncrypted() || documento.getNumberOfPages() > ValidadorSustento.MAXIMO_PAGINAS) {
                return List.of();
            }
            var extractor = new PDFTextStripper();
            extractor.setSortByPosition(true);
            for (int pagina = 1; pagina <= documento.getNumberOfPages(); pagina++) {
                extractor.setStartPage(pagina);
                extractor.setEndPage(pagina);
                buscarFragmentos(extractor.getText(documento), pagina, encontrados);
            }
        }
        return encontrados.values().stream().flatMap(List::stream).toList();
    }

    private static void buscarFragmentos(String texto, int pagina, Map<Campo, List<Fragmento>> encontrados) {
        var lineas = Arrays.stream(texto.split("\\R")).map(linea -> linea.replaceAll("[\\p{Cc}\\p{Cf}]", " ")
                .strip().replaceAll("\\s+", " ")).toList();
        boolean enDescripcion = false;
        for (int indice = 0; indice < lineas.size(); indice++) {
            String linea = lineas.get(indice);
            if (linea.length() > 350) { continue; }
            var rubro = RUBRO.matcher(linea);
            if (rubro.matches()) {
                enDescripcion = RUBRO_DESCRIPCION.matcher(rubro.group(1)).matches();
                continue;
            }
            for (var entrada : PATRONES.entrySet()) {
                registrar(entrada.getKey(), entrada.getValue().matcher(linea), pagina, encontrados);
            }
            if (enDescripcion) {
                registrar(Campo.DIRECCION, DIRECCION_EN_DESCRIPCION.matcher(linea), pagina, encontrados);
                registrar(Campo.SUPERFICIE, AREA_EN_DESCRIPCION.matcher(linea), pagina, encontrados);
            }
            var inicioTitular = INICIO_ULTIMO_TITULAR.matcher(linea);
            if (inicioTitular.find()) {
                var titular = ULTIMO_TITULAR.matcher(linea);
                if (titular.find()) {
                    guardarFragmento(Campo.TITULAR, titular.group(1), pagina, encontrados);
                } else if (linea.indexOf(':', inicioTitular.end()) < 0
                        && indice + 1 < lineas.size() && lineas.get(indice + 1).length() <= 200) {
                    registrar(Campo.TITULAR, ULTIMO_TITULAR.matcher(linea + " " + lineas.get(indice + 1)), pagina, encontrados);
                }
            }
        }
    }

    private static void registrar(Campo campo, Matcher coincidencia, int pagina, Map<Campo, List<Fragmento>> encontrados) {
        while (coincidencia.find()) {
            guardarFragmento(campo, coincidencia.group(1), pagina, encontrados);
        }
    }

    private static void guardarFragmento(Campo campo, String texto, int pagina, Map<Campo, List<Fragmento>> encontrados) {
        String valor = texto.strip();
        var ajeno = DATO_AJENO.matcher(valor);
        if (ajeno.find()) { valor = valor.substring(0, ajeno.start()).replaceAll("[,;: -]+$", "").strip(); }
        if (valor.isEmpty()) { return; }
        String comparable = claveFragmento(campo, valor);
        var mismos = encontrados.computeIfAbsent(campo, ignorado -> new ArrayList<>());
        if (mismos.size() < 2 && mismos.stream().noneMatch(fila -> claveFragmento(campo, fila.texto()).equals(comparable))) {
            mismos.add(new Fragmento(campo, valor, pagina));
        }
    }

    private static String claveFragmento(Campo campo, String texto) {
        return campo == Campo.SUPERFICIE ? normalizarSuperficie(texto) : normalizar(texto);
    }

    public static void main(String[] argumentos) throws IOException {
        if (argumentos.length != 2) { System.exit(2); }
        Files.writeString(Path.of(argumentos[1]), JSON.writeValueAsString(leer(Path.of(argumentos[0]))), StandardCharsets.UTF_8);
    }
}
