package pe.utp.myhome.ubicaciones;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Polígono de referencia del INEI, descargado para el ubigeo 150132. */
@Component
public class TerritorioSjl {
    private static final double RADIO_TIERRA_METROS = 6_371_008.8;
    private record Punto(double longitud, double latitud) { }
    private final List<List<List<Punto>>> poligonos;

    public TerritorioSjl() {
        try (var entrada = new ClassPathResource("static/datos/limite-sjl.geojson").getInputStream()) {
            JsonNode geometria = JsonMapper.builder().build().readTree(entrada).path("geometry");
            if (!"MultiPolygon".equals(geometria.path("type").stringValue())) {
                throw new IllegalStateException("El límite de SJL debe ser un MultiPolygon.");
            }
            List<List<List<Punto>>> resultado = new ArrayList<>();
            for (JsonNode poligono : geometria.path("coordinates")) {
                List<List<Punto>> anillos = new ArrayList<>();
                for (JsonNode anillo : poligono) {
                    List<Punto> puntos = new ArrayList<>();
                    for (JsonNode coordenada : anillo) {
                        puntos.add(new Punto(coordenada.get(0).doubleValue(), coordenada.get(1).doubleValue()));
                    }
                    if (puntos.size() < 4) { throw new IllegalStateException("El límite contiene un anillo incompleto."); }
                    anillos.add(List.copyOf(puntos));
                }
                if (anillos.isEmpty()) { throw new IllegalStateException("El límite contiene un polígono vacío."); }
                resultado.add(List.copyOf(anillos));
            }
            if (resultado.isEmpty()) { throw new IllegalStateException("Falta el límite geográfico de SJL."); }
            poligonos = List.copyOf(resultado);
        } catch (IOException | RuntimeException excepcion) {
            throw new IllegalStateException("No pudimos cargar el límite geográfico de San Juan de Lurigancho.", excepcion);
        }
    }

    public boolean contiene(Double latitud, Double longitud) {
        if (latitud == null || longitud == null || !Double.isFinite(latitud) || !Double.isFinite(longitud)
                || Math.abs(latitud) > 90 || Math.abs(longitud) > 180) { return false; }
        Punto punto = new Punto(longitud, latitud);
        for (List<List<Punto>> poligono : poligonos) {
            if (!dentroDeAnillo(punto, poligono.getFirst())) { continue; }
            boolean enHueco = poligono.stream().skip(1).anyMatch(anillo -> dentroDeAnillo(punto, anillo));
            if (!enHueco) { return true; }
        }
        return false;
    }

    public void validar(Double latitud, Double longitud, Boolean confirmacion) {
        if (!contiene(latitud, longitud)) {
            throw ExcepcionOperacion.datosInvalidos("Selecciona una ubicación válida dentro de San Juan de Lurigancho.");
        }
        if (!Boolean.TRUE.equals(confirmacion)) {
            throw ExcepcionOperacion.datosInvalidos("Confirma que el punto seleccionado corresponde a tu inmueble.");
        }
    }

    public static double distanciaMetros(double latitud, double longitud, double destinoLatitud, double destinoLongitud) {
        double diferenciaLatitud = Math.toRadians(destinoLatitud - latitud);
        double diferenciaLongitud = Math.toRadians(destinoLongitud - longitud);
        double senoLatitud = Math.sin(diferenciaLatitud / 2);
        double senoLongitud = Math.sin(diferenciaLongitud / 2);
        double componente = senoLatitud * senoLatitud
                + Math.cos(Math.toRadians(latitud)) * Math.cos(Math.toRadians(destinoLatitud)) * senoLongitud * senoLongitud;
        return RADIO_TIERRA_METROS * 2 * Math.asin(Math.min(1, Math.sqrt(componente)));
    }

    private boolean dentroDeAnillo(Punto punto, List<Punto> anillo) {
        boolean dentro = false;
        for (int indice = 0, anterior = anillo.size() - 1; indice < anillo.size(); anterior = indice++) {
            Punto inicio = anillo.get(anterior);
            Punto fin = anillo.get(indice);
            double horizontal = fin.longitud() - inicio.longitud();
            double vertical = fin.latitud() - inicio.latitud();
            double distancia = Math.hypot(horizontal, vertical);
            double producto = horizontal * (punto.latitud() - inicio.latitud()) - vertical * (punto.longitud() - inicio.longitud());
            if (distancia > 0 && Math.abs(producto) <= 1e-9 * distancia
                    && punto.longitud() >= Math.min(inicio.longitud(), fin.longitud()) - 1e-9
                    && punto.longitud() <= Math.max(inicio.longitud(), fin.longitud()) + 1e-9
                    && punto.latitud() >= Math.min(inicio.latitud(), fin.latitud()) - 1e-9
                    && punto.latitud() <= Math.max(inicio.latitud(), fin.latitud()) + 1e-9) { return true; }
            if ((inicio.latitud() > punto.latitud()) != (fin.latitud() > punto.latitud())
                    && punto.longitud() < horizontal * (punto.latitud() - inicio.latitud()) / vertical + inicio.longitud()) {
                dentro = !dentro;
            }
        }
        return dentro;
    }
}
