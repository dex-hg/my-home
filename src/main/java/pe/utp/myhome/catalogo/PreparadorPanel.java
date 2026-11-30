package pe.utp.myhome.catalogo;

import java.time.OffsetDateTime;
import java.util.Comparator;
import org.springframework.stereotype.Component;
import org.springframework.ui.Model;
import pe.utp.myhome.alquileres.ServicioAlquileres;
import pe.utp.myhome.alquileres.ServicioRegistrosAlquiler;
import pe.utp.myhome.favoritos.ServicioFavoritos;
import pe.utp.myhome.inmuebles.DatosInmuebleVista;
import pe.utp.myhome.inmuebles.ServicioInmuebles;
import pe.utp.myhome.visitas.ServicioVisitas;

@Component
class PreparadorPanel {
    private final ServicioVisitas visitas;
    private final ServicioAlquileres alquileres;
    private final ServicioRegistrosAlquiler registrosAlquiler;
    private final ServicioInmuebles inmuebles;
    private final ServicioFavoritos favoritos;

    PreparadorPanel(ServicioVisitas visitas, ServicioAlquileres alquileres, ServicioRegistrosAlquiler registrosAlquiler,
                    ServicioInmuebles inmuebles, ServicioFavoritos favoritos) {
        this.visitas = visitas;
        this.alquileres = alquileres;
        this.registrosAlquiler = registrosAlquiler;
        this.inmuebles = inmuebles;
        this.favoritos = favoritos;
    }

    void preparar(boolean propietario, OffsetDateTime ahora, Model modelo) {
        modelo.addAttribute("tituloPagina", propietario ? "Panel de propietario" : "Panel de inquilino");
        modelo.addAttribute("proximasVisitasPanel", visitas.proximasDeCuenta(ahora));
        modelo.addAttribute("totalFavoritosPanel", favoritos.contar());
        if (propietario) {
            var propios = inmuebles.listarParaCuenta().stream().map(DatosInmuebleVista::new).toList();
            modelo.addAttribute("totalPublicacionesPanel", propios.size());
            modelo.addAttribute("publicacionesPorConfirmar", propios.stream().filter(inmueble -> inmueble.requiereConfirmarDisponibilidad(ahora)).count());
            modelo.addAttribute("publicacionesPanel", propios.stream()
                    .sorted(Comparator.<DatosInmuebleVista, Boolean>comparing(inmueble -> !inmueble.isRechazado() || inmueble.isAlquilado())
                            .thenComparing(inmueble -> !inmueble.requiereConfirmarDisponibilidad(ahora)))
                    .limit(3).toList());
            modelo.addAttribute("totalPropuestasPendientesPanel", alquileres.contarEnviadasPendientes());
        } else {
            var recibidas = alquileres.resumirRecibidasPendientes();
            modelo.addAttribute("propuestasPendientesPanel", recibidas.getContent());
            modelo.addAttribute("totalPropuestasPendientesPanel", recibidas.getTotalElements());
            modelo.addAttribute("alquileresActivosPanel", registrosAlquiler.resumirActivosRecibidos());
        }
    }
}
