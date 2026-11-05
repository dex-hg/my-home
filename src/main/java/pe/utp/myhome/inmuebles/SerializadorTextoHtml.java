package pe.utp.myhome.inmuebles;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.SerializerProvider;
import java.io.IOException;
import org.springframework.web.util.HtmlUtils;

/** La plantilla heredada entrega estos valores a un popup que interpreta HTML. */
public class SerializadorTextoHtml extends JsonSerializer<String> {
    @Override
    public void serialize(String valor, JsonGenerator salida, SerializerProvider proveedor) throws IOException {
        salida.writeString(HtmlUtils.htmlEscape(valor, java.nio.charset.StandardCharsets.UTF_8.name()));
    }
}
