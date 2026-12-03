package pe.utp.myhome.archivos;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.apache.pdfbox.io.RandomAccessReadBufferedFile;
import org.apache.pdfbox.pdfparser.PDFParser;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import pe.utp.myhome.compartido.ExcepcionOperacion;

@Component
public class ValidadorSustento {
    static final int MAXIMO_PAGINAS = 12;
    private static final int INVALIDO = 2;
    private static final int LIMITE_SEGUNDOS = 20;

    public void validar(byte[] contenido, String nombre) {
        String error = "El archivo «" + nombre + "» debe ser un PDF válido, sin contraseña y de hasta 12 páginas.";
        if (contenido.length < 8 || !"%PDF-".equals(new String(contenido, 0, 5, StandardCharsets.US_ASCII))) {
            throw ExcepcionOperacion.datosInvalidos(error);
        }
        Path temporal = null;
        Process proceso = null;
        try {
            temporal = Files.createTempFile("myhome-sustento-", ".pdf");
            Files.write(temporal, contenido);
            proceso = procesoPdf(temporal, ValidadorSustento.class).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
            if (!esperarProceso(proceso, ValidadorSustento.class)) {
                throw noDisponible();
            }
            if (proceso.exitValue() == INVALIDO) { throw ExcepcionOperacion.datosInvalidos(error); }
            if (proceso.exitValue() != 0) {
                LoggerFactory.getLogger(ValidadorSustento.class)
                        .warn("El validador de PDF terminó con el código {}.", proceso.exitValue());
                throw noDisponible();
            }
        } catch (InterruptedException excepcion) {
            Thread.currentThread().interrupt();
            throw noDisponible();
        } catch (IOException excepcion) {
            LoggerFactory.getLogger(ValidadorSustento.class)
                    .warn("No se pudo ejecutar el validador de PDF ({}).", excepcion.getClass().getSimpleName());
            throw noDisponible();
        } finally {
            limpiarProceso(proceso, temporal);
        }
    }

    static ProcessBuilder procesoPdf(Path archivo, Class<?> tarea) {
        Path binarios = Path.of(System.getProperty("java.home"), "bin");
        Path java = binarios.resolve("java");
        if (Files.isRegularFile(binarios.resolve("java.exe"))) { java = binarios.resolve("java.exe"); }
        String clase = tarea.getName();
        boolean empaquetado = tarea.getClassLoader().getClass().getName()
                .equals("org.springframework.boot.loader.launch.LaunchedClassLoader");
        // Cada PDF inicia una JVM de vida corta, incluso en servidores con una fracción de CPU.
        List<String> comando = new ArrayList<>(List.of(java.toString(), "-Xmx64m", "-XX:+ExitOnOutOfMemoryError",
                "-XX:ActiveProcessorCount=1", "-XX:+UseSerialGC", "-XX:TieredStopAtLevel=1"));
        if (empaquetado) { comando.add("-Dloader.main=" + clase); }
        comando.addAll(List.of("-cp", System.getProperty("java.class.path"),
                empaquetado ? "org.springframework.boot.loader.launch.PropertiesLauncher" : clase, archivo.toString()));
        ProcessBuilder proceso = new ProcessBuilder(comando).redirectError(ProcessBuilder.Redirect.DISCARD);
        var entorno = proceso.environment();
        String sistemaWindows = entorno.get("SystemRoot");
        entorno.clear();
        if (sistemaWindows != null) { entorno.put("SystemRoot", sistemaWindows); }
        return proceso;
    }

    static boolean esperarProceso(Process proceso, Class<?> tarea) throws InterruptedException {
        if (proceso.waitFor(LIMITE_SEGUNDOS, TimeUnit.SECONDS)) { return true; }
        LoggerFactory.getLogger(ValidadorSustento.class)
                .warn("El proceso {} superó el límite de {} segundos.", tarea.getSimpleName(), LIMITE_SEGUNDOS);
        return false;
    }

    static void limpiarProceso(Process proceso, Path... archivos) {
        if (proceso != null && proceso.isAlive()) {
            proceso.destroyForcibly();
            try { proceso.waitFor(1, TimeUnit.SECONDS); }
            catch (InterruptedException excepcion) { Thread.currentThread().interrupt(); }
        }
        for (Path archivo : archivos) {
            if (archivo == null) { continue; }
            try { Files.deleteIfExists(archivo); }
            catch (IOException excepcion) { archivo.toFile().deleteOnExit(); }
        }
    }

    private ExcepcionOperacion noDisponible() {
        return new ExcepcionOperacion(HttpStatus.SERVICE_UNAVAILABLE, "No pudimos comprobar el PDF. Intenta nuevamente.");
    }

    public static void main(String[] argumentos) {
        if (argumentos.length != 1) { System.exit(INVALIDO); }
        System.exit(esValido(Path.of(argumentos[0])) ? 0 : INVALIDO);
    }

    private static boolean esValido(Path archivo) {
        try (var entrada = new RandomAccessReadBufferedFile(archivo.toString());
             var documento = new PDFParser(entrada).parse(false)) {
            int declaradas = documento.getNumberOfPages();
            if (documento.isEncrypted() || declaradas < 1 || declaradas > MAXIMO_PAGINAS) { return false; }
            int paginas = 0;
            for (var pagina : documento.getPages()) {
                if (++paginas > MAXIMO_PAGINAS || pagina.getMediaBox().getWidth() <= 0
                        || pagina.getMediaBox().getHeight() <= 0) { return false; }
            }
            return paginas == declaradas;
        } catch (IOException | RuntimeException excepcion) {
            return false;
        }
    }
}
