package pe.utp.myhome.correo;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriUtils;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.Validaciones;
import pe.utp.myhome.correo.CorreoTransaccional.Contenido;

@Component
public class PlantillasCorreo {
    public static final int VERSION = 1;
    private static final Locale ESPANOL = Locale.forLanguageTag("es-PE");
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' uuuu 'a las' HH:mm", ESPANOL)
            .withZone(ZoneId.of("America/Lima"));

    public record Accion(String etiqueta, String enlace) {
        @Override public String toString() { return "Accion[enlace protegido]"; }
    }

    private final SpringTemplateEngine html = motor(TemplateMode.HTML, ".html");
    private final SpringTemplateEngine texto = motor(TemplateMode.TEXT, ".txt");
    private final Accion soporte;

    public PlantillasCorreo(@Value("${myhome.correo.soporte:}") String destinoSoporte) {
        try {
            soporte = destinoSoporte.isBlank() ? null : new Accion("Contactar con soporte", "mailto:"
                    + UriUtils.encode(Validaciones.correo(destinoSoporte), StandardCharsets.UTF_8).replace("%40", "@"));
        } catch (ExcepcionOperacion excepcion) {
            throw new IllegalArgumentException("MYHOME_CORREO_SOPORTE debe ser una dirección de correo válida.");
        }
    }

    public Accion soporte() { return soporte; }

    public static String fechaLima(OffsetDateTime fecha) { return FECHA.format(fecha) + " (hora de Lima)"; }

    public Contenido crear(String asunto, List<String> parrafos, Accion accion) {
        return crear(asunto, parrafos, null, accion);
    }

    public Contenido crear(String asunto, List<String> parrafos, String codigo, Accion accion) {
        var contexto = new Context(ESPANOL);
        contexto.setVariable("asunto", asunto);
        contexto.setVariable("parrafos", parrafos);
        contexto.setVariable("codigo", codigo);
        contexto.setVariable("accion", accion);
        String plantilla = "transaccional-v" + VERSION;
        return new Contenido(asunto, texto.process(plantilla, contexto).strip(), html.process(plantilla, contexto));
    }

    private static SpringTemplateEngine motor(TemplateMode modo, String extension) {
        var resolutor = new ClassLoaderTemplateResolver();
        resolutor.setPrefix("templates/correo/");
        resolutor.setSuffix(extension);
        resolutor.setTemplateMode(modo);
        resolutor.setCharacterEncoding(StandardCharsets.UTF_8.name());
        var motor = new SpringTemplateEngine();
        motor.setTemplateResolver(resolutor);
        return motor;
    }
}
