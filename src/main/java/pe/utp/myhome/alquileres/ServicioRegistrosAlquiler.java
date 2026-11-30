package pe.utp.myhome.alquileres;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.utp.myhome.archivos.ArchivosPreparados;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.Validaciones;
import pe.utp.myhome.inmuebles.Inmueble;
import pe.utp.myhome.inmuebles.RepositorioInmuebles;
import pe.utp.myhome.seguridad.ServicioSesion;
import pe.utp.myhome.visitas.CalendarioVisitas;

@Service
@Transactional(readOnly = true)
public class ServicioRegistrosAlquiler {
    private static final int MAXIMO_VERSIONES = 5;
    private static final DateTimeFormatter MOMENTO = DateTimeFormatter.ofPattern("dd/MM/uuuu HH:mm", Locale.forLanguageTag("es-PE"))
            .withZone(ZoneId.of("America/Lima"));
    private final RepositorioRegistrosAlquiler alquileres;
    private final RepositorioContratosAlquiler contratos;
    private final RepositorioAlquileres propuestas;
    private final RepositorioInmuebles inmuebles;
    private final ServicioSesion sesiones;

    public record Contrato(Long id, Long adjuntadoPor, String nombre, OffsetDateTime fechaCarga, int version) {
        public String fechaVisible() { return MOMENTO.format(fechaCarga); }
    }

    public record Registro(Alquiler alquiler, List<Contrato> contratos, boolean gestiona, boolean puedeAdjuntar) {
        public String momento(OffsetDateTime fecha) { return fecha == null ? null : MOMENTO.format(fecha); }
    }

    public record PDF(String nombre, byte[] contenido) { }

    ServicioRegistrosAlquiler(RepositorioRegistrosAlquiler alquileres, RepositorioContratosAlquiler contratos,
                             RepositorioAlquileres propuestas, RepositorioInmuebles inmuebles, ServicioSesion sesiones) {
        this.alquileres = alquileres;
        this.contratos = contratos;
        this.propuestas = propuestas;
        this.inmuebles = inmuebles;
        this.sesiones = sesiones;
    }

    public Registro consultar(Long propuesta) {
        var usuario = sesiones.exigirUsuario();
        var alquiler = parte(propuesta, usuario.getIdUsuario());
        var archivos = contratos.resumir(alquiler.getIdAlquiler()).stream()
                .map(pdf -> new Contrato(pdf.getIdContrato(), pdf.getAdjuntadoPor(), pdf.getNombre(), pdf.getFechaCarga(), pdf.getNumeroVersion()))
                .toList();
        boolean gestiona = "PROPIETARIO".equals(usuario.getRol())
                && usuario.getIdUsuario().equals(alquiler.getPropuesta().getIdPropietario());
        return new Registro(alquiler, archivos, gestiona, archivos.size() < MAXIMO_VERSIONES);
    }

    public Map<Long, String> estadosDeCuenta() {
        return alquileres.estadosDeCuenta(sesiones.exigirUsuario().getIdUsuario()).stream()
                .collect(Collectors.toUnmodifiableMap(RepositorioRegistrosAlquiler.EstadoPorPropuesta::getIdPropuesta,
                        RepositorioRegistrosAlquiler.EstadoPorPropuesta::getEstado));
    }

    public List<Alquiler> resumirActivosRecibidos() {
        return alquileres.resumirActivosRecibidos(sesiones.exigirUsuario().getIdUsuario(), PageRequest.of(0, 3));
    }

    void comprobarAcceso(Long propuesta) { parte(propuesta, sesiones.exigirUsuario().getIdUsuario()); }

    PDF descargar(Long propuesta, Long contrato) {
        Validaciones.identificador(contrato);
        var alquiler = parte(propuesta, sesiones.exigirUsuario().getIdUsuario());
        var pdf = contratos.findByIdAlquilerAndIdContrato(alquiler.getIdAlquiler(), contrato)
                .orElseThrow(ExcepcionOperacion::noEncontrado);
        return new PDF(pdf.nombre(), pdf.contenido());
    }

    @Transactional
    void adjuntar(Long propuesta, ArchivosPreparados.Sustento archivo) {
        var cuenta = sesiones.exigirUsuario().getIdUsuario();
        bloquearInmueble(propuesta);
        sesiones.bloquearUsuario();
        var alquiler = parte(propuesta, cuenta);
        Long idAlquiler = alquiler.getIdAlquiler();
        String huella = huella(archivo.contenido());
        if (contratos.existsByIdAlquilerAndHuella(idAlquiler, huella)) { return; }
        int version = contratos.countByIdAlquiler(idAlquiler) + 1;
        if (version > MAXIMO_VERSIONES) {
            throw ExcepcionOperacion.conflicto("Este alquiler ya tiene cinco contratos adjuntos.");
        }
        contratos.save(new ContratoAlquiler(idAlquiler, cuenta, archivo, version, huella, CalendarioVisitas.ahora()));
    }

    @Transactional
    void completarFechas(Long propuesta, LocalDate inicio, LocalDate fin) {
        Long propietario = sesiones.exigirRol("PROPIETARIO").getIdUsuario();
        bloquearInmueble(propuesta);
        sesiones.bloquearUsuario();
        exigirPropietario(propuesta, propietario).registrarFechas(inicio, fin, propietario, CalendarioVisitas.ahora());
    }

    @Transactional
    void finalizar(Long propuesta) {
        Long propietario = sesiones.exigirRol("PROPIETARIO").getIdUsuario();
        Inmueble inmueble = bloquearInmueble(propuesta);
        sesiones.bloquearUsuario();
        var alquiler = exigirPropietario(propuesta, propietario);
        if (!propietario.equals(inmueble.getIdPropietario())) { throw ExcepcionOperacion.noEncontrado(); }
        if (!alquiler.isActivo()) { return; }
        if (!Inmueble.ALQUILADO.equals(inmueble.getEstadoDisponibilidad())) {
            throw ExcepcionOperacion.conflicto("El inmueble debe figurar como alquilado para registrar el cierre.");
        }
        var ahora = CalendarioVisitas.ahora();
        alquiler.finalizar(propietario, ahora);
        inmueble.liberarEnPausa(ahora);
    }

    private Inmueble bloquearInmueble(Long propuesta) {
        Validaciones.identificador(propuesta);
        Long inmueble = propuestas.buscarIdInmueble(propuesta).orElseThrow(ExcepcionOperacion::noEncontrado);
        return inmuebles.buscarBloqueado(inmueble).orElseThrow(ExcepcionOperacion::noEncontrado);
    }

    private Alquiler parte(Long propuesta, Long cuenta) {
        Validaciones.identificador(propuesta);
        return alquileres.buscarDeParte(propuesta, cuenta).orElseThrow(ExcepcionOperacion::noEncontrado);
    }

    private Alquiler exigirPropietario(Long propuesta, Long propietario) {
        var alquiler = parte(propuesta, propietario);
        if (!propietario.equals(alquiler.getPropuesta().getIdPropietario())) { throw ExcepcionOperacion.noEncontrado(); }
        return alquiler;
    }

    private String huella(byte[] contenido) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(contenido));
        } catch (NoSuchAlgorithmException excepcion) {
            throw new IllegalStateException("SHA-256 no está disponible.", excepcion);
        }
    }
}
