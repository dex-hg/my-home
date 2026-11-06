package pe.utp.myhome.compartido;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;

public final class FormulariosWeb {
    private FormulariosWeb() { }

    public static boolean solicitaPagina(HttpServletRequest solicitud) {
        String aceptado = solicitud.getHeader(HttpHeaders.ACCEPT);
        if (aceptado == null) { return false; }
        try {
            return MediaType.parseMediaTypes(aceptado).stream()
                    .anyMatch(tipo -> "text".equals(tipo.getType()) && "html".equals(tipo.getSubtype())
                            && tipo.getQualityValue() > 0);
        } catch (InvalidMediaTypeException excepcion) {
            return false;
        }
    }
}
