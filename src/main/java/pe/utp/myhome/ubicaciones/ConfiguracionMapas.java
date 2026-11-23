package pe.utp.myhome.ubicaciones;

import java.net.URI;
import java.util.List;
import java.util.stream.Stream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

@ControllerAdvice
public class ConfiguracionMapas {
    private final String baldosas;
    private final List<String> origenes;

    public ConfiguracionMapas(@Value("${myhome.mapas.baldosas-url:}") String baldosas) {
        if (baldosas.isBlank()) { baldosas = "https://tile.openstreetmap.org/{z}/{x}/{y}.png"; }
        if (!baldosas.startsWith("https://") || baldosas.length() > 1024
                || !baldosas.contains("{z}") || !baldosas.contains("{x}") || !baldosas.contains("{y}")) {
            throw urlInvalida();
        }
        this.baldosas = baldosas;
        Stream<String> subdominios = baldosas.contains("{s}") ? Stream.of("a", "b", "c") : Stream.of("a");
        origenes = subdominios.map(subdominio -> origenDe(this.baldosas.replace("{s}", subdominio))).distinct().toList();
    }

    @ModelAttribute("urlBaldosasMapas")
    public String urlBaldosas() { return baldosas; }

    public List<String> origenesBaldosas() { return origenes; }

    private static String origenDe(String plantilla) {
        URI muestra;
        try {
            muestra = URI.create(plantilla.replace("{z}", "0").replace("{x}", "0").replace("{y}", "0").replace("{r}", ""));
        } catch (IllegalArgumentException excepcion) {
            throw urlInvalida();
        }
        String origen = "https://" + muestra.getRawAuthority();
        if (muestra.getHost() == null || muestra.getRawUserInfo() != null || muestra.getRawFragment() != null
                || muestra.getPort() == 0 || muestra.getPort() > 65535
                || !(plantilla.startsWith(origen + "/") || plantilla.startsWith(origen + "?"))) {
            throw urlInvalida();
        }
        return origen;
    }

    private static IllegalArgumentException urlInvalida() {
        return new IllegalArgumentException("Configura una URL HTTPS de baldosas con un host válido y los campos {z}, {x} e {y}.");
    }
}
