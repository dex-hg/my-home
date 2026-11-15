package pe.utp.myhome.inmuebles;

import java.util.Objects;
import org.springframework.stereotype.Component;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.Validaciones;
import pe.utp.myhome.ubicaciones.TerritorioSjl;

@Component
class ReglasUbicacion {
    private static final double LIMITE_METROS = 50;
    private final TerritorioSjl territorio;

    ReglasUbicacion(TerritorioSjl territorio) { this.territorio = territorio; }

    boolean corregir(Inmueble inmueble, DatosUbicacion datos) {
        territorio.validar(datos.latitud(), datos.longitud(), datos.confirmarUbicacion());
        String direccion = datos.direccionReferencia() == null ? inmueble.getDireccionReferencia()
                : Validaciones.texto(datos.direccionReferencia(), 8, 200, "dirección");
        if (inmueble.isUbicacionConfirmada() && Objects.equals(direccion, inmueble.getDireccionReferencia())
                && datos.latitud().equals(inmueble.getLatitud()) && datos.longitud().equals(inmueble.getLongitud())) {
            return false;
        }
        if (ServicioInmuebles.aprobado(inmueble)) { inmueble.fijarReferencia(); }
        if (inmueble.getLatitudReferencia() != null && TerritorioSjl.distanciaMetros(inmueble.getLatitudReferencia(),
                inmueble.getLongitudReferencia(), datos.latitud(), datos.longitud()) > LIMITE_METROS + 0.000_001) {
            throw ExcepcionOperacion.datosInvalidos("El punto debe quedar a un máximo de 50 metros de la primera ubicación aprobada.");
        }
        inmueble.corregirUbicacion(direccion, datos.latitud(), datos.longitud());
        return true;
    }
}
