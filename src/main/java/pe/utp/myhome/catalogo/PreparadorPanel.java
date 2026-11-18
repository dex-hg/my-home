package pe.utp.myhome.catalogo;

import java.time.OffsetDateTime;
import java.util.Comparator;
import org.springframework.stereotype.Component;
import org.springframework.ui.Model;
import pe.utp.myhome.alquileres.ServicioAlquileres;
import pe.utp.myhome.inmuebles.DatosInmuebleVista;
import pe.utp.myhome.inmuebles.ServicioInmuebles;
import pe.utp.myhome.visitas.ServicioVisitas;

@Component
class PreparadorPanel {
    private final ServicioVisitas visitas;
    private final ServicioAlquileres alquileres;
    private final ServicioInmuebles inmuebles;

    PreparadorPanel(ServicioVisitas visitas, ServicioAlquileres alquileres, ServicioInmuebles inmuebles) {
        this.visitas = visitas;
        this.alquileres = alquileres;
        this.inmuebles = inmuebles;
    }

    void preparar(boolean propietario, OffsetDateTime ahora, Model modelo) {
        modelo.addAttribute("tituloPagina", propietario ? "Panel de propietario" : "Panel de inquilino");
        modelo.addAttribute("proximasVisitasPanel", visitas.proximasDeCuenta(ahora));
        if (propietario) {
            var propios = inmuebles.listarParaCuenta().stream().map(DatosInmuebleVista::new).toList();
            modelo.addAttribute("totalPublicacionesPanel", propios.size());
            modelo.addAttribute("publicacionesPanel", propios.stream()
                    .sorted(Comparator.comparing(inmueble -> !inmueble.isRechazado() || inmueble.isAlquilado()))
                    .limit(3).toList());
            modelo.addAttribute("totalPropuestasPendientesPanel", alquileres.contarEnviadasPendientes());
        } else {
            var recibidas = alquileres.resumirRecibidasPendientes();
            modelo.addAttribute("propuestasPendientesPanel", recibidas.getContent());
            modelo.addAttribute("totalPropuestasPendientesPanel", recibidas.getTotalElements());
        }
    }
}
