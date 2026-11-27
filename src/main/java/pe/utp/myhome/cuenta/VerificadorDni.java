package pe.utp.myhome.cuenta;

import java.net.http.HttpClient;
import java.text.Normalizer;
import java.time.Duration;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.http.HttpHeaders;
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
    private static final Logger REGISTRO = LoggerFactory.getLogger(VerificadorDni.class);
    private static final String CONSULTA = "https://api-consultas.intifact.com/api/v1/dni/{dni}";
    private static final int LIMITE_NOMBRE = 150;
    private static final Pattern PARTE_NOMBRE = Pattern.compile("[\\p{L}\\p{M}\\p{Pd} .'’·]+");
    private static final Pattern ESPACIOS = Pattern.compile("(?U)\\s+");
    private static final Pattern SEPARADORES = Pattern.compile("[^\\p{L}\\p{M}]+");
    private static final Pattern FRASE_INSTITUCIONAL = Pattern.compile("(?:^| )(?:OFICINA DE SEGURIDAD"
            + "|SEGURIDAD Y SALUD EN EL TRABAJO|MUNICIPALIDAD DISTRITAL DE"
            + "|MUNICIPALIDAD PROVINCIAL DE|SOCIEDAD ANONIMA CERRADA)(?: |$)");
    private final String claveApi;
    private final RestClient cliente;

    @Autowired
    public VerificadorDni(@Value("${myhome.intifact.api-key:}") String claveApi) {
        this(claveApi, crearCliente());
    }

    public VerificadorDni(String claveApi, RestClient cliente) {
        this.claveApi = claveApi == null ? "" : claveApi.strip();
        this.cliente = cliente;
    }

    String consultarNombre(String dni) {
        if (claveApi.isEmpty()) {
            throw noDisponible();
        }

        JsonNode respuesta = solicitarDni(dni);
        if (respuesta == null || !respuesta.isObject() || !respuesta.path("success").booleanValue(false)) {
            throw noDisponible();
        }
        JsonNode datos = respuesta.path("data");
        if (!datos.isObject() || !dni.equals(datos.path("dni").stringValue(null))) {
            throw nombreInvalido();
        }

        String nombres = leerParteDelNombre(datos, "nombres");
        String apellidos = (leerParteDelNombre(datos, "apellidoPaterno") + " "
                + leerParteDelNombre(datos, "apellidoMaterno")).strip();
        String nombreCompleto = nombres + " " + apellidos;
        if (nombres.isEmpty() || apellidos.isEmpty() || nombreCompleto.length() > LIMITE_NOMBRE
                || contieneFraseInstitucional(nombreCompleto)
                || !coincideConNombreCompleto(datos.path("nombreCompleto"), nombres, apellidos)) {
            throw nombreInvalido();
        }
        return nombreCompleto;
    }

    private JsonNode solicitarDni(String dni) {
        long inicio = System.nanoTime();
        try {
            return cliente.get().uri(CONSULTA, dni).accept(MediaType.APPLICATION_JSON)
                    .headers(cabeceras -> cabeceras.setBearerAuth(claveApi))
                    .exchange((solicitud, respuesta) -> {
                        int estado = respuesta.getStatusCode().value();
                        REGISTRO.debug("Consulta de DNI. HTTP {} en {} ms.",
                                estado, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - inicio));
                        return switch (estado) {
                            case 200 -> respuesta.bodyTo(JsonNode.class);
                            case 404 -> throw documentoNoEncontrado(respuesta.bodyTo(JsonNode.class));
                            case 429 -> throw limiteProveedor(respuesta.getHeaders());
                            default -> throw noDisponible();
                        };
                    });
        } catch (RestClientException | IllegalArgumentException excepcion) {
            REGISTRO.debug("Consulta de DNI fallida tras {} ms.",
                    TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - inicio));
            throw noDisponible();
        }
    }

    private static String leerParteDelNombre(JsonNode datos, String campo) {
        JsonNode valor = datos.path(campo);
        if (valor.isMissingNode() || valor.isNull()) {
            return "";
        }
        String texto = valor.stringValue(null);
        if (texto == null) {
            throw nombreInvalido();
        }
        String parte = normalizarNombre(texto);
        if (!parte.isEmpty() && (!PARTE_NOMBRE.matcher(parte).matches()
                || parte.codePoints().noneMatch(Character::isLetter))) {
            throw nombreInvalido();
        }
        return parte;
    }

    private static String normalizarNombre(String nombre) {
        return ESPACIOS.matcher(Normalizer.normalize(nombre, Normalizer.Form.NFC)).replaceAll(" ").strip();
    }

    private static boolean coincideConNombreCompleto(JsonNode dato, String nombres, String apellidos) {
        if (dato.isMissingNode() || dato.isNull()) {
            return true;
        }
        String texto = dato.stringValue(null);
        if (texto == null) {
            return false;
        }
        String resumen = normalizarNombre(texto);
        if (resumen.isEmpty()) {
            return true;
        }
        String[] partes = resumen.split(",", -1);
        return partes.length == 2 && apellidos.equalsIgnoreCase(partes[0].strip())
                && nombres.equalsIgnoreCase(partes[1].strip());
    }

    private static boolean contieneFraseInstitucional(String nombre) {
        String mayusculas = nombre.toUpperCase(Locale.ROOT)
                .replace('Á', 'A').replace('É', 'E').replace('Í', 'I').replace('Ó', 'O').replace('Ú', 'U');
        String palabras = SEPARADORES.matcher(mayusculas).replaceAll(" ");
        return FRASE_INSTITUCIONAL.matcher(palabras).find();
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

    private static ExcepcionOperacion documentoNoEncontrado(JsonNode respuesta) {
        if (respuesta != null && respuesta.isObject() && !respuesta.path("success").booleanValue(true)) {
            return ExcepcionOperacion.datosInvalidos("No encontramos el DNI ingresado. Revisa el número.");
        }
        return noDisponible();
    }

    private static ExcepcionOperacion limiteProveedor(HttpHeaders cabeceras) {
        long segundos = segundosParaReintentar(cabeceras);
        if (segundos < 0) {
            return new ExcepcionOperacion(HttpStatus.SERVICE_UNAVAILABLE,
                    "La verificación de DNI alcanzó su límite de consultas. Intenta más adelante.");
        }
        String plazo = segundos == 1 ? "1 segundo" : segundos + " segundos";
        if (segundos == 0) {
            plazo = "unos segundos";
        }
        return new ExcepcionOperacion(HttpStatus.SERVICE_UNAVAILABLE,
                "La verificación de DNI está ocupada. Vuelve a intentarlo en " + plazo + ".");
    }

    private static long segundosParaReintentar(HttpHeaders cabeceras) {
        String encabezado = cabeceras.getFirst(HttpHeaders.RETRY_AFTER);
        if (encabezado == null) {
            return -1;
        }
        String valor = encabezado.strip();
        try {
            if (valor.matches("[0-9]+")) {
                return Long.parseLong(valor);
            }
            long espera = cabeceras.getFirstDate(HttpHeaders.RETRY_AFTER) - System.currentTimeMillis();
            return espera > 0 ? TimeUnit.MILLISECONDS.toSeconds(espera - 1) + 1 : 0;
        } catch (IllegalArgumentException excepcion) {
            return -1;
        }
    }

    private static ExcepcionOperacion noDisponible() {
        return new ExcepcionOperacion(HttpStatus.SERVICE_UNAVAILABLE,
                "No pudimos verificar tu DNI en este momento. Intenta más tarde.");
    }

    private static ExcepcionOperacion nombreInvalido() {
        return new ExcepcionOperacion(HttpStatus.SERVICE_UNAVAILABLE,
                "No pudimos obtener un nombre válido para tu DNI. Revisa el número e inténtalo más tarde.");
    }
}
