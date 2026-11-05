package pe.utp.myhome.visitas;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class ControladorVisitas {
    private final ServicioVisitas visitas;

    public ControladorVisitas(ServicioVisitas visitas) { this.visitas = visitas; }

    @PostMapping("/visitas/agendar")
    public String reservar(@ModelAttribute DatosReserva datos) {
        visitas.reservar(datos);
        return "redirect:/?vista=miscitas&msg=Visita+confirmada";
    }

    @PostMapping("/visitas/cancelar")
    public String cancelar(@RequestParam Long idCita,
                           @RequestParam(defaultValue = "miscitas") String origen) {
        visitas.cancelar(idCita);
        return "redirect:/?vista=" + ("agenda".equals(origen) ? "agenda" : "miscitas") + "&msg=Visita+cancelada";
    }
}
