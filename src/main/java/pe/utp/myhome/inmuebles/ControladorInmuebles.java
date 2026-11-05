package pe.utp.myhome.inmuebles;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class ControladorInmuebles {
    private final ServicioInmuebles inmuebles;

    public ControladorInmuebles(ServicioInmuebles inmuebles) { this.inmuebles = inmuebles; }

    @PostMapping("/publicar")
    public String publicar(@ModelAttribute DatosPublicacion datos) {
        inmuebles.publicar(datos);
        return "redirect:/?vista=publicar&msg=Propiedad+enviada+a+revision";
    }

    @PostMapping("/admin/aprobar")
    public String aprobar(@RequestParam Long idInmueble, @RequestParam String sello) {
        // La ruta de aprobación no admite utilizarla como rechazo ni como sello arbitrario.
        pe.utp.myhome.compartido.Validaciones.opcion(sello, ServicioInmuebles.SELLOS_APROBADOS, "sello");
        inmuebles.decidir(idInmueble, sello);
        return "redirect:/?vista=admin";
    }

    @PostMapping("/admin/rechazar")
    public String rechazar(@RequestParam Long idInmueble) {
        inmuebles.decidir(idInmueble, "RECHAZADO");
        return "redirect:/?vista=admin";
    }

    @PostMapping("/admin/inmuebles/asignar")
    public String asignar(@RequestParam Long idInmueble, @RequestParam Long idPropietario) {
        inmuebles.asignarPropietario(idInmueble, idPropietario);
        return "redirect:/?vista=admin";
    }
}
