package pe.utp.myhome.resenas;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;

@Controller
public class ControladorResenas {
    private final ServicioResenas resenas;

    public ControladorResenas(ServicioResenas resenas) { this.resenas = resenas; }

    @PostMapping("/resenas/publicar")
    public String publicar(@ModelAttribute DatosResena datos) {
        resenas.publicar(datos);
        return "redirect:/?vista=buscar&msg=Opinion+registrada";
    }

    @PostMapping("/admin/resenas/eliminar")
    public String moderar(@RequestParam Long idResena) {
        resenas.moderar(idResena);
        return "redirect:/?vista=admin";
    }

    @PostMapping("/admin/resenas/acreditar")
    @ResponseBody
    public AcreditacionResena acreditar(@RequestParam Long idInmueble, @RequestParam Long idInquilino,
                                        @RequestParam String codigoContrato, @RequestParam String observacion) {
        return resenas.acreditar(idInmueble, idInquilino, codigoContrato, observacion);
    }
}
