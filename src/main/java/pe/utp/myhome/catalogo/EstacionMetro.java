package pe.utp.myhome.catalogo;

import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.inmuebles.DatosInmuebleVista;
import pe.utp.myhome.inmuebles.Inmueble;
import pe.utp.myhome.ubicaciones.TerritorioSjl;

/** Nodos de estación de OpenStreetMap en WGS84. Véase README.md, sección Catálogo. */
public enum EstacionMetro {
    BAYOVAR("Bayóvar", -11.95957, -76.98744),
    SANTA_ROSA("Santa Rosa", -11.96827, -76.99366),
    SAN_MARTIN("San Martín", -11.97473, -77.00013),
    SAN_CARLOS("San Carlos", -11.98496, -77.00678),
    LOS_POSTES("Los Postes", -11.99606, -77.01001),
    LOS_JARDINES("Los Jardines", -12.00677, -77.00549),
    PIRAMIDE_DEL_SOL("Pirámide del Sol", -12.01810, -77.00279),
    CAJA_DE_AGUA("Caja de Agua", -12.02773, -77.01120);

    public static final int RADIO_PREDETERMINADO = 800;
    private final String nombre;
    private final double latitud;
    private final double longitud;

    EstacionMetro(String nombre, double latitud, double longitud) {
        this.nombre = nombre;
        this.latitud = latitud;
        this.longitud = longitud;
    }

    public String getNombre() { return nombre; }

    public Double distancia(Inmueble inmueble) {
        return !DatosInmuebleVista.ubicacionPublica(inmueble) ? null
                : TerritorioSjl.distanciaMetros(latitud, longitud, inmueble.getLatitud(), inmueble.getLongitud());
    }

    public static EstacionMetro leer(String nombre) {
        if (nombre == null || nombre.isBlank()) { return null; }
        try {
            return valueOf(nombre);
        } catch (IllegalArgumentException excepcion) {
            throw ExcepcionOperacion.datosInvalidos("Selecciona una estación de la Línea 1 en SJL.");
        }
    }
}
