package pe.utp.myhome.mensajes;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Slice;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.utp.myhome.alquileres.RepositorioRegistrosAlquiler;
import pe.utp.myhome.catalogo.RutasCatalogo;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.Validaciones;
import pe.utp.myhome.cuenta.RepositorioUsuarios;
import pe.utp.myhome.cuenta.Usuario;
import pe.utp.myhome.inmuebles.Inmueble;
import pe.utp.myhome.inmuebles.RepositorioInmuebles;
import pe.utp.myhome.inmuebles.ServicioInmuebles;
import pe.utp.myhome.notificaciones.ServicioNotificaciones;
import pe.utp.myhome.notificaciones.TipoNotificacion;
import pe.utp.myhome.seguridad.ServicioSesion;
import pe.utp.myhome.visitas.CalendarioVisitas;

@Service
@Transactional(readOnly = true)
public class ServicioChat {
    private static final int MENSAJES_POR_PAGINA = 40;
    private static final int ENVIOS_POR_MINUTO = 10;
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("d MMM uuuu, HH:mm",
            Locale.forLanguageTag("es-PE")).withZone(ZoneId.of("America/Lima"));

    private final RepositorioConversacionesChat conversaciones;
    private final RepositorioMensajesChat mensajes;
    private final RepositorioReportesChat reportes;
    private final RepositorioInmuebles inmuebles;
    private final RepositorioRegistrosAlquiler alquileres;
    private final RepositorioUsuarios usuarios;
    private final ServicioSesion sesiones;
    private final ServicioNotificaciones notificaciones;
    private final FiltroMensajesChat filtro;

    ServicioChat(RepositorioConversacionesChat conversaciones, RepositorioMensajesChat mensajes,
                 RepositorioReportesChat reportes, RepositorioInmuebles inmuebles, RepositorioRegistrosAlquiler alquileres,
                 RepositorioUsuarios usuarios, ServicioSesion sesiones, ServicioNotificaciones notificaciones,
                 FiltroMensajesChat filtro) {
        this.conversaciones = conversaciones;
        this.mensajes = mensajes;
        this.reportes = reportes;
        this.inmuebles = inmuebles;
        this.alquileres = alquileres;
        this.usuarios = usuarios;
        this.sesiones = sesiones;
        this.notificaciones = notificaciones;
        this.filtro = filtro;
    }

    public record Hilo(Long idConversacion, Long idInmueble, String titulo, String contraparte, boolean puedeEnviar,
                       String enlaceVisitas, String accionVisitas, List<Mensaje> mensajes, Long antes, Long anteriores) { }

    public record Mensaje(@JsonFormat(shape = JsonFormat.Shape.STRING) Long id, String contenido, String fecha,
                          boolean propio, boolean reportado) { }

    public Slice<?> bandeja(int pagina) {
        Validaciones.numero(pagina, 1, 1_000_000, "página");
        return conversaciones.listar(exigirCuentaParticipante().getIdUsuario(), PageRequest.of(pagina - 1, 15));
    }

    public Hilo iniciar(Long idInmueble) {
        Usuario interesado = exigirCuentaParticipante();
        Inmueble inmueble = buscarInmueble(idInmueble);
        Long titular = exigirOtraCuentaTitular(inmueble, interesado.getIdUsuario());
        Long conversacion = buscarConversacion(inmueble, titular, interesado.getIdUsuario())
                .map(ConversacionChat::id).orElse(null);
        Usuario propietario = buscarCuenta(titular);
        Hilo hilo = prepararHilo(conversacion, inmueble, propietario, interesado, false, List.of(), null, null);
        if (conversacion == null && !hilo.puedeEnviar()) { throw ExcepcionOperacion.noEncontrado(); }
        return hilo;
    }

    public Hilo consultar(Long id, Long antes) {
        return consultar(id, antes, false);
    }

    @Transactional
    public Hilo registrarLectura(Long id, Long antes) {
        return consultar(id, antes, true);
    }

    private Hilo consultar(Long id, Long antes, boolean registrarLectura) {
        Long cuenta = exigirCuentaParticipante().getIdUsuario();
        ConversacionChat conversacion = exigirConversacion(id, cuenta);
        if (antes != null) { Validaciones.identificador(antes); }
        var recientes = mensajes.listar(id, antes, PageRequest.of(0, MENSAJES_POR_PAGINA + 1));
        List<MensajeChat> visibles = recientes.subList(0, Math.min(recientes.size(), MENSAJES_POR_PAGINA));
        Long anteriores = recientes.size() > MENSAJES_POR_PAGINA ? visibles.getLast().id() : null;
        List<Long> recibidos = visibles.stream().filter(mensaje -> !cuenta.equals(mensaje.remitente()))
                .map(MensajeChat::id).toList();
        Set<Long> reportados = recibidos.isEmpty() ? Set.of() : reportes.reportadosPor(cuenta, recibidos);
        List<Mensaje> contenido = visibles.reversed().stream().map(mensaje -> new Mensaje(mensaje.id(),
                mensaje.contenido(), FECHA.format(mensaje.enviadoEn()), cuenta.equals(mensaje.remitente()),
                reportados.contains(mensaje.id()))).toList();
        if (registrarLectura) { notificaciones.atenderMensajes(recibidos); }
        return prepararHilo(id, buscarInmueble(conversacion.inmueble()), buscarCuenta(conversacion.propietario()),
                buscarCuenta(conversacion.inquilino()), cuenta.equals(conversacion.propietario()), contenido, antes, anteriores);
    }

    public Long conversacionDeAviso(Long idMensaje) {
        Validaciones.identificador(idMensaje);
        Long cuenta = exigirCuentaParticipante().getIdUsuario();
        MensajeChat mensaje = mensajes.findById(idMensaje).orElseThrow(ExcepcionOperacion::noEncontrado);
        return exigirConversacion(mensaje.conversacion(), cuenta).id();
    }

    @Transactional
    public Long enviar(Long idConversacion, Long idInmueble, String contenido) {
        Usuario cuenta = exigirCuentaParticipante();
        if ((idConversacion == null) == (idInmueble == null)) {
            throw ExcepcionOperacion.datosInvalidos("Selecciona una conversación o un anuncio.");
        }
        Long remitente = cuenta.getIdUsuario();
        ConversacionChat conversacion = idConversacion == null ? null : exigirConversacion(idConversacion, remitente);
        String texto = comprobarTexto(contenido);
        Long objetivo = conversacion == null ? idInmueble : conversacion.inmueble();
        Validaciones.identificador(objetivo);
        // Mismo orden de bloqueo que visitas y alquileres. Una cuenta comparte el límite entre sus conversaciones.
        Inmueble inmueble = inmuebles.buscarBloqueado(objetivo).orElseThrow(ExcepcionOperacion::noEncontrado);
        Long titular = conversacion == null ? exigirOtraCuentaTitular(inmueble, remitente) : conversacion.propietario();
        Long visitante = conversacion == null ? remitente : conversacion.inquilino();
        var participantes = sesiones.bloquearCuentas(titular, visitante);
        Usuario propietario = participantes.primera();
        Usuario interesado = participantes.segunda();
        sesiones.exigirSesionVigente(titular.equals(remitente) ? propietario : interesado);
        OffsetDateTime ahora = CalendarioVisitas.ahora();
        if (conversacion == null) { conversacion = buscarConversacion(inmueble, titular, visitante).orElse(null); }
        if (!puedeEnviar(inmueble, propietario, interesado, conversacion != null, ahora)) {
            throw ExcepcionOperacion.conflicto("Por el momento esta conversación solo está disponible para consulta.");
        }
        if (mensajes.countByIdRemitenteAndEnviadoEnGreaterThan(remitente, ahora.minusMinutes(1)) >= ENVIOS_POR_MINUTO) {
            throw new ExcepcionOperacion(HttpStatus.TOO_MANY_REQUESTS,
                    "Llegaste al límite de 10 mensajes por minuto. Espera un momento y vuelve a intentarlo.");
        }
        if (conversacion == null) {
            conversacion = conversaciones.save(new ConversacionChat(objetivo, titular, visitante, ahora));
        }
        conversacion.registrarActividad(ahora);
        var mensaje = mensajes.save(new MensajeChat(conversacion.id(), remitente, texto, ahora));
        notificaciones.registrar(conversacion.contraparte(remitente), TipoNotificacion.MENSAJE_CHAT, mensaje.id(),
                "Recibiste un mensaje sobre " + inmueble.getTitulo() + ".");
        return conversacion.id();
    }

    Usuario exigirCuentaParticipante() {
        Usuario cuenta = sesiones.exigirUsuario();
        if (!puedeParticipar(cuenta)) { throw ExcepcionOperacion.prohibido(); }
        return cuenta;
    }

    ConversacionChat exigirConversacion(Long identificador, Long cuenta) {
        Validaciones.identificador(identificador);
        return conversaciones.buscarParticipante(identificador, cuenta).orElseThrow(ExcepcionOperacion::noEncontrado);
    }

    public static String ruta(Long conversacion) {
        return "/?vista=mensajes" + (conversacion == null ? "" : "&conversacion=" + conversacion);
    }

    public static String rutaInicio(Long inmueble) {
        return ruta(null) + (inmueble == null ? "" : "&inmueble=" + inmueble);
    }

    public static String fechaVisible(OffsetDateTime fecha) { return fecha == null ? "" : FECHA.format(fecha); }

    private Hilo prepararHilo(Long conversacion, Inmueble inmueble, Usuario propietario, Usuario interesado,
                              boolean vistaPropietario, List<Mensaje> contenido, Long antes, Long anteriores) {
        Long idInmueble = inmueble.getIdInmueble();
        OffsetDateTime ahora = CalendarioVisitas.ahora();
        boolean visitaDisponible = ServicioInmuebles.habilitadoParaVisitas(inmueble)
                && propietario.getIdUsuario().equals(inmueble.getIdPropietario())
                && ServicioInmuebles.titularHabilitado(propietario, ahora);
        String enlace = null;
        String accion = null;
        if (visitaDisponible) {
            enlace = vistaPropietario ? "/?vista=agenda" : RutasCatalogo.retomar(null, idInmueble, "visita");
            accion = vistaPropietario ? "Ver agenda" : "Agendar visita";
        }
        return new Hilo(conversacion, idInmueble, inmueble.getTitulo(),
                (vistaPropietario ? interesado : propietario).getNombreCompleto(),
                puedeEnviar(inmueble, propietario, interesado, conversacion != null, ahora), enlace, accion,
                contenido, antes, anteriores);
    }

    private boolean puedeEnviar(Inmueble inmueble, Usuario propietario, Usuario interesado, boolean existente, OffsetDateTime fecha) {
        if (!propietario.getIdUsuario().equals(inmueble.getIdPropietario()) || !ServicioInmuebles.titularHabilitado(propietario, fecha)
                || !puedeParticipar(interesado) || !interesado.accesoDisponible(fecha) || !ServicioInmuebles.aprobado(inmueble)) {
            return false;
        }
        if (inmueble.isPausado()) { return existente; }
        return ServicioInmuebles.habilitadoParaVisitas(inmueble)
                || alquileres.parejaActiva(inmueble.getIdInmueble(), propietario.getIdUsuario(), interesado.getIdUsuario());
    }

    private static boolean puedeParticipar(Usuario cuenta) {
        return "INQUILINO".equals(cuenta.getRol()) || "PROPIETARIO".equals(cuenta.getRol());
    }

    private String comprobarTexto(String contenido) {
        String texto = Validaciones.texto(contenido, 1, MensajeChat.MAXIMO_CARACTERES, "mensaje");
        if (texto.codePoints().noneMatch(caracter -> !Character.isWhitespace(caracter)
                && !Character.isSpaceChar(caracter) && Character.getType(caracter) != Character.FORMAT)) {
            throw ExcepcionOperacion.datosInvalidos("Escribe un mensaje para poder enviarlo.");
        }
        if (filtro.bloquea(texto)) {
            throw ExcepcionOperacion.datosInvalidos("Tu mensaje fue bloqueado por lenguaje ofensivo o discriminatorio. "
                    + "Reformula el texto con respeto e inténtalo de nuevo.");
        }
        return texto;
    }

    private Inmueble buscarInmueble(Long identificador) {
        Validaciones.identificador(identificador);
        return inmuebles.findById(identificador).orElseThrow(ExcepcionOperacion::noEncontrado);
    }

    private Usuario buscarCuenta(Long identificador) {
        return usuarios.findById(identificador).orElseThrow(ExcepcionOperacion::noEncontrado);
    }

    private Long exigirOtraCuentaTitular(Inmueble inmueble, Long interesado) {
        Long titular = inmueble.getIdPropietario();
        if (titular == null || Objects.equals(titular, interesado)) { throw ExcepcionOperacion.noEncontrado(); }
        return titular;
    }

    private Optional<ConversacionChat> buscarConversacion(Inmueble inmueble, Long titular, Long interesado) {
        return conversaciones.findByIdInmuebleAndIdPropietarioAndIdInquilino(inmueble.getIdInmueble(), titular, interesado);
    }
}
