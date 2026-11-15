package pe.utp.myhome.archivos;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import pe.utp.myhome.archivos.AnalizadorPartidaRegistral.Datos;
import pe.utp.myhome.archivos.AnalizadorPartidaRegistral.Resultado;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.Validaciones;
import pe.utp.myhome.inmuebles.Inmueble;
import pe.utp.myhome.inmuebles.RepositorioInmuebles;
import pe.utp.myhome.seguridad.ServicioSesion;
import tools.jackson.databind.json.JsonMapper;

@Service
public class ServicioCotejoSustento {
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/uuuu HH:mm")
            .withZone(ZoneId.of("America/Lima"));
    public record VistaCotejo(int edicion, boolean pendiente, String fecha, Resultado resultado) { }
    record Tarea(Long id, Long inmueble, int intento, Datos datos) { }

    private final RepositorioCotejosSustento cotejos;
    private final RepositorioSustentos sustentos;
    private final RepositorioInmuebles inmuebles;
    private final ServicioSesion sesiones;
    private final JsonMapper json = JsonMapper.shared();

    ServicioCotejoSustento(RepositorioCotejosSustento cotejos, RepositorioSustentos sustentos, RepositorioInmuebles inmuebles,
                           ServicioSesion sesiones) {
        this.cotejos = cotejos;
        this.sustentos = sustentos;
        this.inmuebles = inmuebles;
        this.sesiones = sesiones;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void programar(Inmueble inmueble) {
        programarCotejo(inmueble);
    }

    private void programarCotejo(Inmueble inmueble) {
        Long identificador = inmueble.getIdInmueble();
        cotejos.superar(identificador, CotejoSustento.Estado.PENDIENTE, CotejoSustento.Estado.SUPERADO);
        Long documento = usaPartida(inmueble) ? inmueble.getIdSustentoActual() : null;
        if (documento != null || inmueble.isUbicacionConfirmada()) {
            int edicion = inmueble.nuevaEdicionCotejo();
            cotejos.save(new CotejoSustento(identificador, documento, edicion, ahora()));
        } else if (inmueble.getRevisionCotejo() > 0) {
            inmueble.nuevaEdicionCotejo();
        }
    }

    @Transactional
    public void solicitar(Long identificador) {
        sesiones.exigirRol("ADMIN");
        Validaciones.identificador(identificador);
        var inmueble = inmuebles.buscarBloqueado(identificador).orElseThrow(ExcepcionOperacion::noEncontrado);
        if ((!usaPartida(inmueble) || inmueble.getIdSustentoActual() == null) && !inmueble.isUbicacionConfirmada()) {
            throw ExcepcionOperacion.conflicto("Se necesita una partida adjunta o un punto confirmado para iniciar el cotejo.");
        }
        if (cotejos.findByIdInmuebleAndEdicion(identificador, inmueble.getRevisionCotejo()).filter(CotejoSustento::pendiente).isEmpty()) {
            programarCotejo(inmueble);
        }
    }

    @Transactional(readOnly = true)
    public VistaCotejo consultar(Inmueble inmueble) {
        sesiones.exigirRol("ADMIN");
        return cotejos.findByIdInmuebleAndEdicion(inmueble.getIdInmueble(), inmueble.getRevisionCotejo())
                .map(cotejo -> new VistaCotejo(cotejo.edicion(), cotejo.pendiente(),
                        cotejo.terminadoEn() == null ? null : FECHA.format(cotejo.terminadoEn()),
                        cotejo.resultado() == null ? null : json.readValue(cotejo.resultado(), Resultado.class)))
                .orElse(null);
    }

    @Transactional
    Tarea tomar() {
        var cotejo = cotejos.tomarSiguiente(ahora()).orElse(null);
        if (cotejo == null) { return null; }
        var inmueble = inmuebles.findById(cotejo.inmueble()).orElse(null);
        if (inmueble == null || inmueble.getRevisionCotejo() != cotejo.edicion() || cotejo.intentos() >= 2) {
            return new Tarea(cotejo.id(), cotejo.inmueble(), cotejo.intentos(), null);
        }
        cotejo.tomar(ahora());
        byte[] pdf = cotejo.sustento() == null ? null : sustentos.findByIdInmuebleAndIdSustento(cotejo.inmueble(), cotejo.sustento())
                .map(SustentoAnuncio::contenido).orElse(null);
        var datos = new Datos(inmueble.getCodigoDocumento(), inmueble.getPropietarioNombre(), inmueble.getDireccionReferencia(),
                inmueble.getAreaM2(), inmueble.isUbicacionConfirmada() ? inmueble.getLatitud() : null,
                inmueble.isUbicacionConfirmada() ? inmueble.getLongitud() : null, usaPartida(inmueble), pdf);
        return new Tarea(cotejo.id(), cotejo.inmueble(), cotejo.intentos(), datos);
    }

    @Transactional
    void finalizar(Tarea tarea, Resultado resultado) {
        var inmueble = inmuebles.buscarBloqueado(tarea.inmueble()).orElse(null);
        if (inmueble == null) { return; }
        var cotejo = cotejos.findById(tarea.id()).orElse(null);
        if (cotejo == null || !cotejo.pendiente() || cotejo.intentos() != tarea.intento()
                || cotejo.edicion() != inmueble.getRevisionCotejo()
                || (cotejo.sustento() != null && !Objects.equals(cotejo.sustento(), inmueble.getIdSustentoActual()))) { return; }
        var detalle = resultado == null ? new Resultado("Cotejo interrumpido. Puedes solicitarlo de nuevo.", List.of()) : resultado;
        cotejo.terminar(json.writeValueAsString(detalle), ahora());
    }

    private boolean usaPartida(Inmueble inmueble) { return "Partida Registral SUNARP".equals(inmueble.getTipoAcreditacion()); }
    private OffsetDateTime ahora() { return OffsetDateTime.now(ZoneOffset.UTC); }
}
