package pe.utp.myhome.catalogo;

import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.utp.myhome.inmuebles.Inmueble;
import pe.utp.myhome.inmuebles.RepositorioInmuebles;

/** Consulta pública heredada. Las escrituras pertenecen a los servicios de cada módulo. */
@Service
@Transactional(readOnly = true)
public class ServicioCatalogo {
    private final RepositorioInmuebles inmuebles;

    public ServicioCatalogo(RepositorioInmuebles inmuebles) { this.inmuebles = inmuebles; }

    public List<Inmueble> listarPublicos() { return inmuebles.listarPublicos(); }

    public List<Inmueble> filtrar(List<Inmueble> catalogo, FiltrosCatalogo filtros) {
        return catalogo.stream().filter(filtros::coincide).toList();
    }
}
