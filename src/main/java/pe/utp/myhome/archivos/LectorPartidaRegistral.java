package pe.utp.myhome.archivos;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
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
    private static final Map<Campo, Pattern> PATRONES = Map.of(
            Campo.PARTIDA, patron("partida(?: (?:registral|electr[oó]nica))?(?:\\s+n[.°ºo]*\\s*)?" + SEPARADOR
                    + "([A-Z0-9]{5,18})(?:\\s.*)?"),
            Campo.TITULAR, patron("(?:titular(?:es)?(?: registral(?:es)?)?|propietario(?:s)?)" + SEPARADOR + "(.{3,200})"),
            Campo.DIRECCION, patron("(?:direcci[oó]n|ubicaci[oó]n) (?:del predio|del inmueble)" + SEPARADOR + "(.{8,200})"),
            Campo.SUPERFICIE, patron("(?:[aá]rea|superficie) (?:del predio|del inmueble)" + SEPARADOR
                    + "(\\d{1,6}(?:[.,]\\d{1,4})?)\\s*(?:m[2²]|metros cuadrados)(?:[.]|\\s.*)?"));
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
            if (!proceso.waitFor(8, TimeUnit.SECONDS) || proceso.exitValue() != 0 || Files.size(salida) > MAXIMO_SALIDA) {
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
        for (String linea : texto.split("\\R")) {
            String limpia = linea.replaceAll("[\\p{Cc}\\p{Cf}]", " ").strip().replaceAll("\\s+", " ");
            if (limpia.length() > 350) { continue; }
            for (var entrada : PATRONES.entrySet()) {
                var coincidencia = entrada.getValue().matcher(limpia);
                if (!coincidencia.matches()) { continue; }
                String valor = coincidencia.group(1).strip();
                var ajeno = DATO_AJENO.matcher(valor);
                if (ajeno.find()) { valor = valor.substring(0, ajeno.start()).replaceAll("[,;: -]+$", "").strip(); }
                if (valor.isEmpty()) { continue; }
                String comparable = normalizar(valor);
                var campo = entrada.getKey();
                var mismos = encontrados.computeIfAbsent(campo, ignorado -> new ArrayList<>());
                if (mismos.size() < 2 && mismos.stream().noneMatch(fila -> normalizar(fila.texto()).equals(comparable))) {
                    mismos.add(new Fragmento(campo, valor, pagina));
                }
            }
        }
    }

    public static void main(String[] argumentos) throws IOException {
        if (argumentos.length != 2) { System.exit(2); }
        Files.writeString(Path.of(argumentos[1]), JSON.writeValueAsString(leer(Path.of(argumentos[0]))), StandardCharsets.UTF_8);
    }
}
