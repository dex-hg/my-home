package pe.utp.myhome.archivos;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.Validaciones;
import pe.utp.myhome.cuenta.RepositorioUsuarios;
import pe.utp.myhome.inmuebles.Inmueble;
import pe.utp.myhome.inmuebles.RepositorioInmuebles;
import pe.utp.myhome.inmuebles.ServicioInmuebles;
import pe.utp.myhome.seguridad.ServicioSesion;

@Service
public class ServicioArchivos {
    private final RepositorioFotos fotos;
    private final RepositorioSustentos sustentos;
    private final RepositorioInmuebles inmuebles;
    private final RepositorioUsuarios usuarios;
    private final ServicioSesion sesiones;
    private final ServicioModeracionFotos moderacion;

    public ServicioArchivos(RepositorioFotos fotos, RepositorioSustentos sustentos,
                            RepositorioInmuebles inmuebles, RepositorioUsuarios usuarios, ServicioSesion sesiones,
                            ServicioModeracionFotos moderacion) {
        this.fotos = fotos;
        this.sustentos = sustentos;
        this.inmuebles = inmuebles;
        this.usuarios = usuarios;
        this.sesiones = sesiones;
        this.moderacion = moderacion;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public boolean aplicar(Inmueble inmueble, ArchivosPreparados carga, boolean conservarSustento) {
        boolean fotosCambiadas = carga.cambiaFotos() && moderacion.programar(inmueble, carga);
        boolean sustentoCambiado = aplicarSustento(inmueble, carga.sustento(), conservarSustento);
        if (fotosCambiadas || sustentoCambiado) {
            inmueble.registrarCambioArchivos();
            return true;
        }
        return false;
    }

    private boolean aplicarSustento(Inmueble inmueble, ArchivosPreparados.Sustento archivo, boolean conservar) {
        if (archivo != null) {
            Long identificador = inmueble.getIdInmueble();
            int version = sustentos.ultimaVersion(identificador) + 1;
            var guardado = sustentos.save(new SustentoAnuncio(identificador, version, archivo, OffsetDateTime.now(ZoneOffset.UTC)));
            inmueble.setIdSustentoActual(guardado.id());
            return true;
        }
        if (!conservar && inmueble.getIdSustentoActual() != null) {
            inmueble.setIdSustentoActual(null);
            return true;
        }
        return false;
    }

    @Transactional(readOnly = true)
    public Inmueble consultarPrivado(Long identificador) {
        Inmueble inmueble = buscar(identificador);
        if (!accesoPrivado(inmueble)) { throw ExcepcionOperacion.noEncontrado(); }
        return inmueble;
    }

    @Transactional(readOnly = true)
    public List<FotoAnuncio.Resumen> consultarFotos(Inmueble inmueble) {
        if (!puedeVerFotos(inmueble)) { return List.of(); }
        return fotos.resumir(inmueble.getIdInmueble()).stream()
                .sorted(Comparator.comparing(foto -> !foto.getIdFoto().equals(inmueble.getIdFotoPortada())))
                .toList();
    }

    @Transactional(readOnly = true)
    public Map<Long, SustentoAnuncio.Resumen> resumirSustentos(Collection<Long> identificadores) {
        if (identificadores.isEmpty()) { return Map.of(); }
        return sustentos.resumir(identificadores).stream()
                .collect(Collectors.toMap(SustentoAnuncio.Resumen::getIdSustento, Function.identity()));
    }

    public SustentoAnuncio.Resumen sustentoActual(Inmueble inmueble) {
        Long identificador = inmueble.getIdSustentoActual();
        return identificador == null ? null : resumirSustentos(List.of(identificador)).get(identificador);
    }

    @Transactional(readOnly = true)
    public byte[] descargarFoto(Long idInmueble, Long idFoto, boolean miniatura) {
        Validaciones.identificador(idFoto);
        Inmueble inmueble = buscar(idInmueble);
        boolean privada = accesoPrivado(inmueble);
        if (!privada && !galeriaPublica(inmueble)) {
            throw ExcepcionOperacion.noEncontrado();
        }
        return (miniatura ? fotos.miniatura(idInmueble, idFoto, privada) : fotos.contenido(idInmueble, idFoto, privada))
                .orElseThrow(ExcepcionOperacion::noEncontrado);
    }

    @Transactional(readOnly = true)
    public ArchivosPreparados.Sustento descargarSustento(Long idInmueble, Long idSustento) {
        consultarPrivado(idInmueble);
        Validaciones.identificador(idSustento);
        var archivo = sustentos.findByIdInmuebleAndIdSustento(idInmueble, idSustento)
                .orElseThrow(ExcepcionOperacion::noEncontrado);
        return new ArchivosPreparados.Sustento(archivo.nombre(), archivo.contenido());
    }

    private Inmueble buscar(Long identificador) {
        Validaciones.identificador(identificador);
        return inmuebles.findById(identificador).orElseThrow(ExcepcionOperacion::noEncontrado);
    }

    private boolean puedeVerFotos(Inmueble inmueble) {
        return galeriaPublica(inmueble) || accesoPrivado(inmueble);
    }

    private boolean galeriaPublica(Inmueble inmueble) {
        return ServicioInmuebles.habilitadoParaVisitas(inmueble) && !usuarios.estaVetada(inmueble.getIdPropietario());
    }
    private boolean accesoPrivado(Inmueble inmueble) {
        var usuario = sesiones.actual();
        return usuario != null && ("ADMIN".equals(usuario.getRol())
                || ("PROPIETARIO".equals(usuario.getRol()) && usuario.getIdUsuario().equals(inmueble.getIdPropietario())));
    }
}
