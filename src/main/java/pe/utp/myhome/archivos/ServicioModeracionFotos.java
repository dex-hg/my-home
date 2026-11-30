package pe.utp.myhome.archivos;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.Validaciones;
import pe.utp.myhome.inmuebles.Inmueble;
import pe.utp.myhome.inmuebles.RepositorioInmuebles;
import pe.utp.myhome.moderacion.AnalizadorFotos.Resultado;
import pe.utp.myhome.moderacion.ClienteGemini;
import pe.utp.myhome.seguridad.ServicioSesion;
import static pe.utp.myhome.archivos.RevisionFoto.Estado.*;

@Service
public class ServicioModeracionFotos {
    public record FilaFoto(RevisionFoto revision, int edicion) { }
    public interface InmueblePendiente {
        Long getIdInmueble();
        String getTitulo();
        long getTotal();
    }
    record Tarea(Long revision, Long inmueble, int intento, byte[] jpeg) { }

    private final RepositorioFotos fotos;
    private final RepositorioLotesFotos lotes;
    private final RepositorioRevisionesFoto revisiones;
    private final RepositorioInmuebles inmuebles;
    private final ClienteGemini gemini;
    private final ServicioSesion sesiones;

    ServicioModeracionFotos(RepositorioFotos fotos, RepositorioLotesFotos lotes, RepositorioRevisionesFoto revisiones,
                            RepositorioInmuebles inmuebles, ClienteGemini gemini, ServicioSesion sesiones) {
        this.fotos = fotos;
        this.lotes = lotes;
        this.revisiones = revisiones;
        this.inmuebles = inmuebles;
        this.gemini = gemini;
        this.sesiones = sesiones;
    }

    /** El guardado del anuncio mantiene el bloqueo del inmueble durante esta operación. */
    @Transactional(propagation = Propagation.MANDATORY)
    boolean programar(Inmueble inmueble, ArchivosPreparados carga) {
        Long identificador = inmueble.getIdInmueble();
        var actuales = fotos.resumir(identificador).stream().map(FotoAnuncio.Resumen::getIdFoto).toList();
        var retirar = new HashSet<>(carga.retirar());
        if (retirar.size() != carga.retirar().size() || !actuales.containsAll(retirar)) {
            throw ExcepcionOperacion.datosInvalidos("Solo puedes retirar fotografías admitidas de este anuncio.");
        }
        var conservadas = actuales.stream().filter(foto -> !retirar.contains(foto)).toList();
        if (conservadas.size() + carga.fotos().size() > ArchivosPreparados.MAXIMO_FOTOS) {
            throw ExcepcionOperacion.datosInvalidos("El anuncio admite hasta " + ArchivosPreparados.MAXIMO_FOTOS
                    + " fotografías. Retira alguna para añadir más.");
        }
        var nuevas = new ArrayList<Long>();
        for (var archivo : carga.fotos()) {
            nuevas.add(fotos.save(new FotoAnuncio(identificador, archivo)).id());
        }
        Long anterior = inmueble.getIdFotoPortada();
        Long preferida = elegirPortada(carga.portada(), anterior, conservadas, nuevas);
        if (nuevas.isEmpty() && retirar.isEmpty() && Objects.equals(preferida, anterior)) { return false; }
        superarLoteActivo(identificador);
        if (nuevas.isEmpty()) {
            inmueble.setIdFotoPortada(preferida);
            if (!retirar.isEmpty()) { fotos.retirar(identificador, retirar); }
            return true;
        }
        OffsetDateTime ahora = ahora();
        Long lote = lotes.save(new LoteFotos(identificador, inmueble.getRevisionArchivos() + 1, preferida, anterior, retirar, ahora)).id();
        for (int indice = 0; indice < nuevas.size(); indice++) {
            revisiones.save(new RevisionFoto(lote, nuevas.get(indice), carga.fotos().get(indice).nombre(),
                    gemini.modo() == ClienteGemini.Modo.MESA, ahora));
        }
        return true;
    }

    private void superarLoteActivo(Long inmueble) {
        lotes.findByIdInmuebleAndEstado(inmueble, LoteFotos.Estado.ACTIVO).ifPresent(lote -> {
            var descartadas = new ArrayList<Long>();
            for (RevisionFoto revision : revisiones.findByIdLoteOrderByIdRevision(lote.id())) {
                if (revision.abierta()) {
                    descartadas.add(revision.getIdFoto());
                    revision.superar();
                }
            }
            lote.superar();
            lotes.flush();
            if (!descartadas.isEmpty()) { fotos.retirar(inmueble, descartadas); }
        });
    }

    @Transactional
    Tarea tomar() {
        var revision = revisiones.tomarSiguiente(ahora()).orElse(null);
        if (revision == null) { return null; }
        var lote = lotes.findById(revision.lote()).orElseThrow();
        if (revision.intentos() >= 2) { return new Tarea(revision.getIdRevision(), lote.inmueble(), revision.intentos(), null); }
        revision.tomar(ahora());
        byte[] jpeg = fotos.miniatura(lote.inmueble(), revision.getIdFoto(), true).orElse(null);
        return new Tarea(revision.getIdRevision(), lote.inmueble(), revision.intentos(), jpeg);
    }

    @Transactional
    void finalizar(Tarea tarea, Resultado resultado) {
        var inmueble = inmuebles.buscarBloqueado(tarea.inmueble()).orElse(null);
        if (inmueble == null) { return; }
        var revision = revisiones.findById(tarea.revision()).orElse(null);
        if (revision == null || revision.estado() != PENDIENTE || revision.intentos() != tarea.intento()) { return; }
        var lote = lotes.findById(revision.lote()).orElseThrow();
        if (!lote.activo()) { return; }
        revision.analizar(resultado, gemini.modo() == ClienteGemini.Modo.AUTOMATICO, ahora());
        aplicarResultado(inmueble, lote, revision);
    }

    @Transactional
    public void decidir(Long idInmueble, Long idRevision, String accion, String motivo) {
        var administrador = sesiones.exigirRol("ADMIN");
        Validaciones.identificador(idInmueble);
        Validaciones.identificador(idRevision);
        boolean aceptar = "ADMITIR".equals(Validaciones.opcion(accion, Set.of("ADMITIR", "RECHAZAR"), "decisión"));
        String fundamento = aceptar ? null : Validaciones.texto(motivo, 3, 300, "motivo");
        var inmueble = inmuebles.buscarBloqueado(idInmueble).orElseThrow(ExcepcionOperacion::noEncontrado);
        var revision = revisiones.findById(idRevision).orElseThrow(ExcepcionOperacion::noEncontrado);
        var lote = lotes.findById(revision.lote()).filter(item -> idInmueble.equals(item.inmueble()))
                .orElseThrow(ExcepcionOperacion::noEncontrado);
        if (!lote.activo() || !revision.isEnMesa()) {
            throw ExcepcionOperacion.conflicto("La fotografía ya no está pendiente de revisión.");
        }
        revision.decidir(aceptar, administrador.getIdUsuario(), fundamento, ahora());
        aplicarResultado(inmueble, lote, revision);
    }

    private void aplicarResultado(Inmueble inmueble, LoteFotos lote, RevisionFoto revision) {
        if (revision.estado() == RECHAZADA) { fotos.retirar(lote.inmueble(), List.of(revision.getIdFoto())); }
        if (revision.estado() == ACEPTADA) { incorporarAdmitidas(inmueble, lote); }
        if (revisiones.findByIdLoteOrderByIdRevision(lote.id()).stream().noneMatch(RevisionFoto::abierta)) { lote.cerrar(); }
    }

    private void incorporarAdmitidas(Inmueble inmueble, LoteFotos lote) {
        var todas = revisiones.findByIdLoteOrderByIdRevision(lote.id());
        var aceptadas = todas.stream().filter(r -> r.estado() == ACEPTADA).map(RevisionFoto::getIdFoto).toList();
        boolean preferidaEnRevision = todas.stream().anyMatch(r -> r.getIdFoto().equals(lote.portadaPreferida())
                && r.estado() != ACEPTADA);
        var retiros = new HashSet<>(lote.retiros());
        if (preferidaEnRevision) { retiros.remove(lote.portadaAnterior()); }
        fotos.publicar(lote.inmueble(), aceptadas);
        if (!retiros.isEmpty()) { fotos.retirar(lote.inmueble(), retiros); }
        var publicadas = fotos.resumir(lote.inmueble()).stream().map(FotoAnuncio.Resumen::getIdFoto).toList();
        Long portada = lote.portadaPreferida();
        if (!publicadas.contains(portada)) {
            Long anterior = lote.portadaAnterior();
            boolean portadaExterna = anterior == null && inmueble.getImagenUrl() != null && !inmueble.getImagenUrl().isBlank();
            portada = anterior != null && publicadas.contains(anterior) ? anterior
                    : portadaExterna || publicadas.isEmpty() ? null : publicadas.getFirst();
        }
        inmueble.setIdFotoPortada(portada);
        inmueble.registrarCambioArchivos();
    }

    @Transactional(readOnly = true)
    public List<FilaFoto> historial(Inmueble inmueble) {
        var usuario = sesiones.exigirUsuario();
        if (!"ADMIN".equals(usuario.getRol()) && !usuario.getIdUsuario().equals(inmueble.getIdPropietario())) {
            throw ExcepcionOperacion.noEncontrado();
        }
        return revisiones.historial(inmueble.getIdInmueble(), PageRequest.of(0, 30)).stream()
                .map(fila -> new FilaFoto(fila.getRevision(), fila.getEdicion())).toList();
    }

    @Transactional(readOnly = true)
    public List<InmueblePendiente> pendientes() {
        sesiones.exigirRol("ADMIN");
        return revisiones.pendientes(MESA, PageRequest.of(0, 20));
    }

    private Long elegirPortada(String eleccion, Long actual, List<Long> conservadas, List<Long> nuevas) {
        if (eleccion.isEmpty()) {
            if (actual != null && conservadas.contains(actual)) { return actual; }
            if (!conservadas.isEmpty()) { return conservadas.getFirst(); }
            return nuevas.isEmpty() ? null : nuevas.getFirst();
        }
        try {
            if (eleccion.startsWith("guardada-")) {
                Long identificador = Long.valueOf(eleccion.substring("guardada-".length()));
                if (conservadas.contains(identificador)) { return identificador; }
            } else if (eleccion.startsWith("nueva-")) {
                int indice = Integer.parseInt(eleccion.substring("nueva-".length()));
                if (indice >= 0 && indice < nuevas.size()) { return nuevas.get(indice); }
            }
        } catch (NumberFormatException excepcion) {
            throw portadaInvalida();
        }
        throw portadaInvalida();
    }

    private ExcepcionOperacion portadaInvalida() {
        return ExcepcionOperacion.datosInvalidos("Elige para la portada una fotografía que vayas a conservar.");
    }

    private OffsetDateTime ahora() { return OffsetDateTime.now(ZoneOffset.UTC); }
}
