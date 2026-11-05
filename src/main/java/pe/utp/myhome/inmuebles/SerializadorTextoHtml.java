package pe.utp.myhome.inmuebles;

import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.SerializationContext;
import org.springframework.web.util.HtmlUtils;

/** La plantilla heredada entrega estos valores a un popup que interpreta HTML. */
public class SerializadorTextoHtml extends ValueSerializer<String> {
    @Override
    public void serialize(String valor, JsonGenerator salida, SerializationContext proveedor) {
        salida.writeString(HtmlUtils.htmlEscape(valor, java.nio.charset.StandardCharsets.UTF_8.name()));
    }
}
