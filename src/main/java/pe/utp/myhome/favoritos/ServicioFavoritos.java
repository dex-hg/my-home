package pe.utp.myhome.favoritos;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.Validaciones;
import pe.utp.myhome.inmuebles.DatosInmuebleVista;
import pe.utp.myhome.inmuebles.Inmueble;
import pe.utp.myhome.inmuebles.RepositorioInmuebles;
import pe.utp.myhome.inmuebles.ServicioInmuebles;
import pe.utp.myhome.seguridad.ServicioSesion;

@Service
@Transactional(readOnly = true)
public class ServicioFavoritos {
    private static final int TAMANO_PAGINA = 20;
    private final RepositorioFavoritos favoritos;
    private final RepositorioInmuebles inmuebles;
    private final ServicioSesion sesiones;

    public record Guardado(Long idInmueble, String titulo, String estado, DatosInmuebleVista anuncio) { }

    ServicioFavoritos(RepositorioFavoritos favoritos, RepositorioInmuebles inmuebles, ServicioSesion sesiones) {
        this.favoritos = favoritos;
        this.inmuebles = inmuebles;
        this.sesiones = sesiones;
    }

    public long contar() { return favoritos.contar(sesiones.exigirUsuario().getIdUsuario()); }

    public Set<Long> identificarGuardados() { return favoritos.identificar(sesiones.exigirUsuario().getIdUsuario()); }

    public Page<Guardado> listar(int pagina) {
        Validaciones.numero(pagina, 1, 1_000_000, "página");
        Long cuenta = sesiones.exigirUsuario().getIdUsuario();
        var filas = favoritos.listar(cuenta, PageRequest.of(pagina - 1, TAMANO_PAGINA));
        if (pagina > 1 && filas.isEmpty()) {
            filas = favoritos.listar(cuenta, PageRequest.of(Math.max(0, filas.getTotalPages() - 1), TAMANO_PAGINA));
        }
        if (filas.isEmpty()) { return filas.map(fila -> sinDatosPublicos(fila, null)); }
        var identificadores = filas.stream().map(FavoritoInmueble::inmueble).toList();
        var publicos = inmuebles.listarPublicosEntre(identificadores).stream()
                .collect(Collectors.toMap(Inmueble::getIdInmueble, Function.identity()));
        var otros = inmuebles.findAllById(identificadores.stream().filter(id -> !publicos.containsKey(id)).toList()).stream()
                .collect(Collectors.toMap(Inmueble::getIdInmueble, Function.identity()));
        return filas.map(fila -> {
            Inmueble publicado = publicos.get(fila.inmueble());
            return publicado == null ? sinDatosPublicos(fila, otros.get(fila.inmueble()))
                    : new Guardado(fila.inmueble(), publicado.getTitulo(), "Disponible", new DatosInmuebleVista(publicado));
        });
    }

    private Guardado sinDatosPublicos(FavoritoInmueble favorito, Inmueble inmueble) {
        String estado = "No disponible";
        if (inmueble != null && Inmueble.ALQUILADO.equals(inmueble.getEstadoDisponibilidad())) { estado = "Alquilado"; }
        else if (inmueble != null && inmueble.isPausado()) { estado = "Pausado"; }
        return new Guardado(favorito.inmueble(), favorito.tituloGuardado(), estado, null);
    }

    @Transactional
    void guardar(Long identificador) {
        Validaciones.identificador(identificador);
        Long cuenta = sesiones.exigirUsuario().getIdUsuario();
        var inmueble = inmuebles.buscarBloqueado(identificador).filter(ServicioInmuebles::habilitadoParaVisitas)
                .orElseThrow(ExcepcionOperacion::noEncontrado);
        var partes = sesiones.bloquearCuentas(cuenta, inmueble.getIdPropietario());
        sesiones.exigirSesionVigente(partes.primera());
        var ahora = OffsetDateTime.now(ZoneOffset.UTC);
        if (!ServicioInmuebles.titularHabilitado(partes.segunda(), ahora)) { throw ExcepcionOperacion.noEncontrado(); }
        if (!favoritos.existe(cuenta, identificador)) {
            favoritos.save(new FavoritoInmueble(cuenta, identificador, inmueble.getTitulo(), ahora));
        }
    }

    @Transactional
    void quitar(Long identificador) {
        Validaciones.identificador(identificador);
        favoritos.quitar(sesiones.bloquearUsuario().getIdUsuario(), identificador);
    }
}
