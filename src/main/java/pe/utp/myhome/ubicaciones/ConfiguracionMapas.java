package pe.utp.myhome.ubicaciones;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

@ControllerAdvice
public class ConfiguracionMapas {
    private final String baldosas;

    public ConfiguracionMapas(@Value("${myhome.mapas.baldosas-url:}") String baldosas) {
        if (baldosas.isBlank()) { baldosas = "https://tile.openstreetmap.org/{z}/{x}/{y}.png"; }
        if (!baldosas.startsWith("https://") || baldosas.length() > 1024
                || !baldosas.contains("{z}") || !baldosas.contains("{x}") || !baldosas.contains("{y}")) {
            throw new IllegalArgumentException("Configura una URL HTTPS de baldosas con {z}, {x} e {y}.");
        }
        this.baldosas = baldosas;
    }

    @ModelAttribute("urlBaldosasMapas")
    public String urlBaldosas() { return baldosas; }
}
