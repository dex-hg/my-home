package pe.utp.myhome.cuenta;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import tools.jackson.databind.JsonNode;

@Component
@Lazy
public class VerificadorDni {
    private static final String CONSULTA = "https://dniruc.apisperu.com/api/v1/dni/{dni}?token={token}";
    private static final String SIN_RESULTADOS = "No se encontraron resultados.";
    private static final Pattern PARTE_NOMBRE = Pattern.compile("[\\p{L}\\p{M}\\p{Pd} .'’·]+");
    private final String token;
    private final RestClient cliente;

    @Autowired
    public VerificadorDni(@Value("${myhome.apisperu.token:}") String token) {
        this(token, crearCliente());
    }

    public VerificadorDni(String token, RestClient cliente) {
        this.token = token.strip();
        this.cliente = cliente;
    }

    String consultarNombre(String dni) {
        if (token.isEmpty()) {
            throw noDisponible();
        }

        JsonNode datos;
        try {
            datos = cliente.get().uri(CONSULTA, dni, token).accept(MediaType.APPLICATION_JSON)
                    .exchange((solicitud, respuesta) -> {
                        if (!respuesta.getStatusCode().is2xxSuccessful()) {
                            throw noDisponible();
                        }
                        return respuesta.bodyTo(JsonNode.class);
                    });
        } catch (RestClientException excepcion) {
            // La URL del proveedor incluye el token. No propagar errores que puedan contenerla.
            throw noDisponible();
        }
        if (datos == null || !datos.isObject()) {
            throw noDisponible();
        }
        JsonNode exito = datos.path("success");
        if (!exito.isMissingNode() && !exito.booleanValue(false)) {
            if (exito.isBoolean() && SIN_RESULTADOS.equalsIgnoreCase(datos.path("message").stringValue("").strip())) {
                throw ExcepcionOperacion.datosInvalidos("No encontramos el DNI ingresado. Revisa el número.");
            }
            throw noDisponible();
        }
        if (!dni.equals(datos.path("dni").stringValue(""))) {
            throw noDisponible();
        }

        String nombres = leerParteDelNombre(datos, "nombres");
        String apellidos = (leerParteDelNombre(datos, "apellidoPaterno") + " "
                + leerParteDelNombre(datos, "apellidoMaterno")).strip();
        String nombreCompleto = nombres + " " + apellidos;
        if (nombreCompleto.length() > 150 || !PARTE_NOMBRE.matcher(nombreCompleto).matches()
                || nombres.codePoints().noneMatch(Character::isLetter)
                || apellidos.codePoints().noneMatch(Character::isLetter)) {
            throw new ExcepcionOperacion(HttpStatus.SERVICE_UNAVAILABLE,
                    "No pudimos obtener un nombre válido para tu DNI. Intenta más tarde.");
        }
        return nombreCompleto;
    }

    private static String leerParteDelNombre(JsonNode datos, String campo) {
        return datos.path(campo).stringValue("").replaceAll("(?U)\\s+", " ").strip();
    }

    private static RestClient crearCliente() {
        HttpClient http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        var solicitudes = new JdkClientHttpRequestFactory(http);
        solicitudes.setReadTimeout(Duration.ofSeconds(5));
        return RestClient.builder().requestFactory(solicitudes).build();
    }

    private static ExcepcionOperacion noDisponible() {
        return new ExcepcionOperacion(HttpStatus.SERVICE_UNAVAILABLE,
                "No pudimos verificar tu DNI en este momento. Intenta más tarde.");
    }
}
