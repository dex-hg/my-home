package pe.utp.myhome.catalogo;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.util.UriUtils;
import pe.utp.myhome.alquileres.ServicioAlquileres;
import pe.utp.myhome.alquileres.ServicioRegistrosAlquiler;
import pe.utp.myhome.archivos.ServicioArchivos;
import pe.utp.myhome.archivos.ServicioCotejoSustento;
import pe.utp.myhome.archivos.ServicioModeracionFotos;
import pe.utp.myhome.notificaciones.ServicioNotificaciones;
import pe.utp.myhome.notificaciones.CategoriaAvisoCorreo;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.cuenta.Usuario;
import pe.utp.myhome.favoritos.ServicioFavoritos;
import pe.utp.myhome.favoritos.TablaComparacionFavoritos;
import pe.utp.myhome.inmuebles.DatosInmuebleVista;
import pe.utp.myhome.inmuebles.DatosPublicacion;
import pe.utp.myhome.inmuebles.DatosUbicacion;
import pe.utp.myhome.inmuebles.ServicioUbicacionInmueble;
import pe.utp.myhome.inmuebles.Inmueble;
import pe.utp.myhome.inmuebles.ServicioInmuebles;
import pe.utp.myhome.inmuebles.ServicioFichaVivienda;
import pe.utp.myhome.inmuebles.ServicioVivienda;
import pe.utp.myhome.inmuebles.TipoVivienda;
import pe.utp.myhome.mensajes.ServicioChat;
import pe.utp.myhome.mensajes.ServicioReportesChat;
import pe.utp.myhome.resenas.ServicioResenas;
import pe.utp.myhome.seguridad.ServicioSesion;
import pe.utp.myhome.visitas.CalendarioVisitas;
import pe.utp.myhome.visitas.CitaVisita;
import pe.utp.myhome.visitas.DatosDisponibilidad;
import pe.utp.myhome.visitas.DatosReserva;
import pe.utp.myhome.visitas.ServicioVisitas;
import pe.utp.myhome.visitas.ServicioDisponibilidad;

@Controller
public class ControladorPaginas {
    private final ServicioCatalogo catalogo;
    private final ServicioInmuebles inmuebles;
    private final ServicioVisitas visitas;
    private final ServicioResenas resenas;
    private final ServicioSesion sesiones;
    private final PreparadorMesa mesa;
    private final PreparadorPanel panel;
    private final ServicioAlquileres alquileres;
    private final ServicioNotificaciones notificaciones;
    private final ServicioUbicacionInmueble ubicaciones;
    private final ServicioArchivos archivos;
    private final ServicioDisponibilidad horarios;
    private final ServicioModeracionFotos moderacion;
    private final ServicioCotejoSustento cotejo;
    private final ServicioChat chat;
    private final ServicioReportesChat reportesChat;
    private final ServicioFichaVivienda fichas;
    private final ServicioFavoritos favoritos;
    private final ServicioBusquedas busquedas;
    private final ServicioRegistrosAlquiler registrosAlquiler;

    public ControladorPaginas(ServicioCatalogo catalogo, ServicioInmuebles inmuebles, ServicioVisitas visitas,
                            ServicioResenas resenas, ServicioSesion sesiones, PreparadorMesa mesa, PreparadorPanel panel,
                            ServicioAlquileres alquileres, ServicioNotificaciones notificaciones,
                            ServicioUbicacionInmueble ubicaciones, ServicioArchivos archivos, ServicioDisponibilidad horarios,
                            ServicioModeracionFotos moderacion, ServicioCotejoSustento cotejo, ServicioChat chat,
                            ServicioReportesChat reportesChat, ServicioFichaVivienda fichas, ServicioFavoritos favoritos,
                            ServicioBusquedas busquedas, ServicioRegistrosAlquiler registrosAlquiler) {
        this.catalogo = catalogo;
        this.inmuebles = inmuebles;
        this.visitas = visitas;
        this.resenas = resenas;
        this.sesiones = sesiones;
        this.mesa = mesa;
        this.panel = panel;
        this.alquileres = alquileres;
        this.notificaciones = notificaciones;
        this.ubicaciones = ubicaciones;
        this.archivos = archivos;
        this.horarios = horarios;
        this.moderacion = moderacion;
        this.cotejo = cotejo;
        this.chat = chat;
        this.reportesChat = reportesChat;
        this.fichas = fichas;
        this.favoritos = favoritos;
        this.busquedas = busquedas;
        this.registrosAlquiler = registrosAlquiler;
    }

    @GetMapping("/")
    public String inicio(@RequestParam(defaultValue = "inicio") String vista,
                         @RequestParam(required = false) String modo,
                         @RequestParam(required = false) String orden,
                         @RequestParam(required = false) String perfil,
                         @RequestParam(required = false) String regreso,
                         @RequestParam(required = false) Long aviso,
                         @RequestParam(name = "inmueble", required = false) Long inmuebleObjetivo,
                         @RequestParam(required = false) Long editar,
                         @RequestParam(required = false) Long editarBusqueda,
                         @RequestParam(required = false) Long propuesta,
                         @RequestParam(name = "comparar", required = false) List<Long> comparados,
                         @RequestParam(defaultValue = "false") boolean nuevo,
                         @RequestParam(required = false) String accion,
                         @RequestParam(name = "cuenta", required = false) Long cuentaAdministrada,
                         @RequestParam(defaultValue = "1") int pagina,
                         @RequestParam(defaultValue = "false") boolean soloNoLeidas,
                         @RequestParam(required = false) Long conversacion,
                         @RequestParam(required = false) Long antes,
                         @RequestParam(name = "historial", defaultValue = "false") boolean verHistorialChat,
                         @RequestParam(required = false) Long reporte,
                         @RequestParam(defaultValue = "false") boolean resueltos,
                         HttpServletRequest solicitud, HttpServletResponse respuesta, Model modelo) {
        if (!Set.of("inicio", "buscar", "publicar", "agenda", "miscitas", "admin", "panel", "cuenta", "login", "registro", "nosotros",
                "notificaciones", "historial-anuncio", "ubicacion", "archivos", "disponibilidad", "mensajes", "datos-anuncio",
                "favoritos", "busquedas", "comparar", "alquiler").contains(vista)) {
            throw ExcepcionOperacion.noEncontrado();
        }
        Usuario usuario = sesiones.actual();
        if (usuario != null && "buscar".equals(vista) && "chat".equals(accion)
                && inmuebleObjetivo != null && inmuebleObjetivo > 0) {
            String origen = RutasCatalogo.busqueda(RutasCatalogo.leerFiltros(solicitud::getParameter), "mapa".equals(modo), orden);
            return "redirect:" + RutasCatalogo.conOrigenBusqueda(ServicioChat.rutaInicio(inmuebleObjetivo),
                    "/?vista=buscar".equals(origen) ? null : origen);
        }
        if ("mensajes".equals(vista) && usuario == null) {
            String destino = inmuebleObjetivo == null ? "" : "&regreso=" + UriUtils.encodeQueryParam(
                    RutasCatalogo.retomar(regreso, inmuebleObjetivo, "chat"), StandardCharsets.UTF_8);
            return "redirect:/?vista=login" + destino;
        }
        if (usuario != null && Set.of("inicio", "login", "registro").contains(vista)) {
            if ("login".equals(vista) && aviso != null && aviso > 0) { return "redirect:/notificaciones/enlace?id=" + aviso; }
            String destinoPendiente = "inicio".equals(vista) ? null : RutasCatalogo.validarRegreso(regreso);
            return "redirect:" + (destinoPendiente == null ? sesiones.destinoInicial() : destinoPendiente);
        }
        if (Set.of("publicar", "agenda", "miscitas", "admin", "panel", "cuenta", "notificaciones", "historial-anuncio",
                "ubicacion", "archivos", "disponibilidad", "datos-anuncio", "favoritos", "busquedas", "comparar", "alquiler").contains(vista)
                && usuario == null) {
            return "redirect:/?vista=login";
        }
        if (Set.of("publicar", "agenda", "disponibilidad").contains(vista)) { sesiones.exigirRol("PROPIETARIO"); }
        if ("admin".equals(vista)) { sesiones.exigirRol("ADMIN"); }
        if ("panel".equals(vista) && !Set.of("INQUILINO", "PROPIETARIO").contains(usuario.getRol())) {
            return "redirect:" + sesiones.destinoInicial();
        }
        modelo.addAttribute("vistaActiva", vista);
        modelo.addAttribute("usuarioActual", usuario);
        OffsetDateTime ahora = CalendarioVisitas.ahora();
        prepararAgenda(vista, usuario, ahora, modelo);
        modelo.addAttribute("tiposVivienda", TipoVivienda.values());

        if ("inicio".equals(vista)) {
            modelo.addAttribute("inmueblesPortada", catalogo.listarParaPortada().stream().map(DatosInmuebleVista::new).toList());
        } else if ("buscar".equals(vista)) {
            var filtros = RutasCatalogo.leerFiltros(solicitud::getParameter);
            List<Inmueble> publicos = catalogo.listarPublicos();
            boolean mapa = "mapa".equals(modo);
            String ordenSeleccionado = RutasCatalogo.ordenValido(orden) ? orden : "";
            List<Inmueble> filtrados = catalogo.filtrar(publicos, filtros);
            if (!ordenSeleccionado.isEmpty()) {
                Comparator<Inmueble> porPrecio = Comparator.comparing(Inmueble::getPrecioMensualSoles);
                filtrados = filtrados.stream().sorted("precio-asc".equals(ordenSeleccionado)
                        ? porPrecio : porPrecio.reversed()).toList();
            }
            modelo.addAttribute("totalInmuebles", publicos.size());
            modelo.addAttribute("tipoOpSel", filtros.modalidad());
            modelo.addAttribute("tipoViviendaSel", filtros.tipo());
            modelo.addAttribute("zonaSel", filtros.zona());
            modelo.addAttribute("presupuestoSel", filtros.presupuesto());
            modelo.addAttribute("habitacionesSel", filtros.habitaciones());
            modelo.addAttribute("perfilSel", filtros.perfil());
            modelo.addAttribute("hijosSel", filtros.hijos());
            modelo.addAttribute("mascotasSel", filtros.mascotas());
            modelo.addAttribute("estacionesMetro", EstacionMetro.values());
            modelo.addAttribute("estacionMetroSel", filtros.estacion());
            modelo.addAttribute("radioMetroSel", filtros.radio() == null ? EstacionMetro.RADIO_PREDETERMINADO : filtros.radio());
            modelo.addAttribute("modoMapa", mapa);
            modelo.addAttribute("ordenSel", ordenSeleccionado);
            String busqueda = RutasCatalogo.busqueda(filtros, mapa, ordenSeleccionado);
            if (editarBusqueda != null) {
                if (usuario == null) { return "redirect:/?vista=login"; }
                respuesta.setHeader("Cache-Control", "no-store");
                modelo.addAttribute("busquedaEnEdicion", busquedas.consultar(editarBusqueda));
            }
            String rutaNavegacion = RutasCatalogo.editarBusqueda(busqueda, editarBusqueda);
            modelo.addAttribute("urlBusqueda", busqueda);
            modelo.addAttribute("urlCrearAlerta", RutasCatalogo.abrirAlerta(busqueda));
            if (editarBusqueda == null && "true".equals(solicitud.getParameter("alerta"))) {
                modelo.addAttribute("alertaAbierta", true);
                if (usuario != null) {
                    respuesta.setHeader("Cache-Control", "no-store");
                    modelo.addAttribute("busquedaEquivalente", busquedas.consultarEquivalente(busqueda));
                }
            }
            modelo.addAttribute("parametrosParaOrdenar", RutasCatalogo.parametrosParaOrdenar(rutaNavegacion));
            modelo.addAttribute("urlLista", RutasCatalogo.modo(rutaNavegacion, false));
            modelo.addAttribute("urlMapa", RutasCatalogo.modo(rutaNavegacion, true));
            modelo.addAttribute("urlSinFiltros", RutasCatalogo.sinFiltros(rutaNavegacion));
            modelo.addAttribute("filtrosActivos", RutasCatalogo.filtrosActivos(rutaNavegacion));
            modelo.addAttribute("favoritosGuardados", usuario == null ? Set.of() : favoritos.identificarGuardados());
            prepararBusqueda(filtrados, usuario, inmuebleObjetivo, accion, mapa, filtros.estacion(), ahora, modelo);
        } else if ("ubicacion".equals(vista)) {
            Inmueble inmueble = ubicaciones.consultar(inmuebleObjetivo);
            modelo.addAttribute("inmuebleUbicacion", inmueble);
            modelo.addAttribute("soloConsultaUbicacion", "ADMIN".equals(usuario.getRol()) || !inmueble.estaDisponible()
                    || "RECHAZADO".equals(inmueble.getSelloVerificacion()));
            if (!modelo.containsAttribute("ubicacionPrevia")) { modelo.addAttribute("ubicacionPrevia", DatosUbicacion.desde(inmueble)); }
        } else if ("disponibilidad".equals(vista)) {
            var editor = horarios.consultar(inmuebleObjetivo);
            modelo.addAttribute("editorDisponibilidad", editor);
            modelo.addAttribute("maximoFranjas", CalendarioVisitas.MAXIMO_FRANJAS_POR_DIA);
            var excepcionPrevia = (DatosDisponibilidad.DatosExcepcion) modelo.getAttribute("excepcionPrevia");
            modelo.addAttribute("franjasExcepcionPrevias", excepcionPrevia == null ? List.of()
                    : ServicioDisponibilidad.horasPrevias(excepcionPrevia.franjas()));
        } else if ("archivos".equals(vista)) {
            Inmueble inmueble = archivos.consultarPrivado(inmuebleObjetivo);
            prepararArchivos(inmueble, modelo);
            if ("ADMIN".equals(usuario.getRol())) { modelo.addAttribute("cotejoSustento", cotejo.consultar(inmueble)); }
            modelo.addAttribute("inmuebleArchivos", inmueble);
            modelo.addAttribute("soloConsultaArchivos", "ADMIN".equals(usuario.getRol()) || !inmueble.estaDisponible()
                    || "RECHAZADO".equals(inmueble.getSelloVerificacion()));
        } else if ("historial-anuncio".equals(vista)) {
            var historial = inmuebles.consultarHistorial(inmuebleObjetivo);
            modelo.addAttribute("historialAnuncio", historial);
            modelo.addAttribute("sustentosHistorial", archivos.resumirSustentos(historial.eventos().stream()
                    .map(evento -> evento.getIdSustento()).filter(Objects::nonNull).distinct().toList()));
        } else if ("notificaciones".equals(vista)) {
            modelo.addAttribute("bandejaNotificaciones", notificaciones.listar(pagina, soloNoLeidas));
            modelo.addAttribute("soloNoLeidas", soloNoLeidas);
        } else if ("favoritos".equals(vista)) {
            respuesta.setHeader("Cache-Control", "no-store");
            modelo.addAttribute("tituloPagina", "Favoritos");
            modelo.addAttribute("bandejaFavoritos", favoritos.listar(pagina));
        } else if ("busquedas".equals(vista)) {
            respuesta.setHeader("Cache-Control", "no-store");
            modelo.addAttribute("tituloPagina", "Búsquedas guardadas");
            modelo.addAttribute("busquedasGuardadas", busquedas.listar());
            modelo.addAttribute("correoDeBusquedasActivo", CategoriaAvisoCorreo.BUSQUEDAS.habilitada(usuario));
        } else if ("comparar".equals(vista)) {
            respuesta.setHeader("Cache-Control", "no-store");
            modelo.addAttribute("tituloPagina", "Comparar anuncios");
            modelo.addAttribute("tablaComparacion", new TablaComparacionFavoritos(favoritos.comparar(comparados)));
            modelo.addAttribute("opcionesComparar", favoritos.opcionesComparar());
        } else if ("alquiler".equals(vista)) {
            respuesta.setHeader("Cache-Control", "no-store");
            modelo.addAttribute("tituloPagina", "Registro de alquiler");
            modelo.addAttribute("registroAlquiler", registrosAlquiler.consultar(propuesta));
        } else if ("mensajes".equals(vista)) {
            respuesta.setHeader("Cache-Control", "no-store");
            String origen = RutasCatalogo.origenBusqueda(regreso);
            modelo.addAttribute("regresoCatalogoChat", origen);
            if (verHistorialChat) {
                modelo.addAttribute("historialChat", reportesChat.historialPropio(pagina));
            } else {
                var hilo = conversacion != null ? chat.consultar(conversacion, antes)
                        : inmuebleObjetivo == null ? null : chat.iniciar(inmuebleObjetivo);
                if (conversacion == null && hilo != null && hilo.idConversacion() != null) {
                    if (!modelo.containsAttribute("borradorChat") && !modelo.containsAttribute("mensajeError")) {
                        return "redirect:" + RutasCatalogo.conOrigenBusqueda(ServicioChat.ruta(hilo.idConversacion()), origen);
                    }
                    hilo = chat.consultar(hilo.idConversacion(), null);
                }
                modelo.addAttribute("hiloChat", hilo);
                modelo.addAttribute("bandejaChat", chat.bandeja(pagina));
                modelo.addAttribute("motivosReporteChat", reportesChat.motivos());
            }
        } else if ("admin".equals(vista)) {
            mesa.preparar(solicitud.getParameter("seccion"), solicitud.getParameter("estado"),
                    solicitud.getParameter("consulta"), cuentaAdministrada, pagina, reporte, resueltos, modelo);
        } else if ("panel".equals(vista)) {
            panel.preparar("PROPIETARIO".equals(usuario.getRol()), ahora, modelo);
        } else if ("publicar".equals(vista)) {
            modelo.addAttribute("modosCobroServicios", ServicioVivienda.Cobro.values());
            prepararPublicaciones(nuevo, editar, modelo);
        } else if ("datos-anuncio".equals(vista)) {
            Inmueble inmueble = fichas.consultar(inmuebleObjetivo);
            modelo.addAttribute("tituloPagina", "Editar ficha del anuncio");
            modelo.addAttribute("inmuebleFicha", inmueble);
            modelo.addAttribute("modosCobroServicios", ServicioVivienda.Cobro.values());
            if (!modelo.containsAttribute("editorFicha")) { modelo.addAttribute("editorFicha", ServicioFichaVivienda.Edicion.desde(inmueble)); }
        } else if ("login".equals(vista) || "registro".equals(vista)) {
            modelo.addAttribute("regreso", RutasCatalogo.validarRegreso(regreso));
            if ("login".equals(vista) && aviso != null && aviso > 0) { modelo.addAttribute("avisoIngreso", aviso); }
            modelo.addAttribute("perfilRegistro", "PROPIETARIO".equals(perfil) ? "PROPIETARIO" : "INQUILINO");
        } else if ("cuenta".equals(vista)) {
            modelo.addAttribute("avisoVisitas", CategoriaAvisoCorreo.VISITAS.habilitada(usuario));
            modelo.addAttribute("avisoAnuncios", CategoriaAvisoCorreo.ANUNCIOS.habilitada(usuario));
            modelo.addAttribute("avisoAlquileres", CategoriaAvisoCorreo.ALQUILERES.habilitada(usuario));
            modelo.addAttribute("avisoBusquedas", CategoriaAvisoCorreo.BUSQUEDAS.habilitada(usuario));
        }
        modelo.addAttribute("cantidadNotificacionesSinLeer", usuario == null ? 0 : notificaciones.contarSinLeer());
        return "index";
    }

    private void prepararPublicaciones(boolean nuevo, Long editar, Model modelo) {
        modelo.addAttribute("formularioPublicacion", nuevo || editar != null);
        if (editar != null) {
            modelo.addAttribute("tituloPagina", "Corregir anuncio rechazado");
            Inmueble correccion = inmuebles.cargarParaCorregir(editar);
            modelo.addAttribute("inmuebleEdicion", correccion);
            prepararArchivos(correccion, modelo);
            if (!modelo.containsAttribute("publicacionPrevia")) {
                modelo.addAttribute("publicacionPrevia", DatosPublicacion.desde(correccion));
            }
        } else if (nuevo) {
            modelo.addAttribute("tituloPagina", "Nuevo anuncio");
        } else {
            modelo.addAttribute("tituloPagina", "Mis publicaciones");
            List<Inmueble> visibles = inmuebles.listarParaCuenta();
            modelo.addAttribute("todosInmuebles", visibles.stream().map(DatosInmuebleVista::new).toList());
            Set<Long> propios = visibles.stream().map(Inmueble::getIdInmueble).collect(Collectors.toSet());
            modelo.addAttribute("resenas", resenas.listarPublicas().stream()
                    .filter(opinion -> propios.contains(opinion.getIdInmueble())).toList());
        }
    }

    private void prepararArchivos(Inmueble inmueble, Model modelo) {
        modelo.addAttribute("sustentoAnuncio", archivos.sustentoActual(inmueble));
        modelo.addAttribute("fotosAnuncio", archivos.consultarFotos(inmueble));
        modelo.addAttribute("revisionFotos", moderacion.historial(inmueble));
    }

    private void prepararBusqueda(List<Inmueble> filtrados, Usuario usuario, Long objetivo, String accion,
                                  boolean mapa, EstacionMetro estacion, OffsetDateTime ahora, Model modelo) {
        Inmueble inmueble = objetivo == null ? null : filtrados.stream()
                .filter(candidato -> objetivo.equals(candidato.getIdInmueble())).findFirst().orElse(null);
        if (modelo.getAttribute("favoritoOrigen") instanceof Long favoritoOrigen) {
            modelo.addAttribute("favoritoEnVista", inmueble == null
                    ? filtrados.stream().anyMatch(resultado -> favoritoOrigen.equals(resultado.getIdInmueble()))
                    : favoritoOrigen.equals(inmueble.getIdInmueble()));
        }
        if (inmueble != null) {
            prepararFicha(inmueble, usuario, accion, ahora, modelo);
            return;
        }
        var resultados = filtrados.stream()
                .map(resultado -> new DatosInmuebleVista(resultado, estacion == null ? null : estacion.distancia(resultado)))
                .toList();
        modelo.addAttribute("inmuebles", resultados);
        modelo.addAttribute("totalFiltrados", resultados.size());
        if (mapa) {
            modelo.addAttribute("inmueblesMapa", resultados.stream().filter(this::ubicable).toList());
        }
        if (objetivo != null) {
            modelo.addAttribute("mensajeError", "El anuncio ya no está disponible en esta búsqueda.");
            modelo.addAttribute("anuncioNoDisponible", true);
        }
    }

    private boolean ubicable(DatosInmuebleVista inmueble) {
        Double latitud = inmueble.getLatitud();
        Double longitud = inmueble.getLongitud();
        return latitud != null && longitud != null && Math.abs(latitud) <= 90 && Math.abs(longitud) <= 180;
    }

    private void prepararFicha(Inmueble inmueble, Usuario usuario, String accion, OffsetDateTime ahora, Model modelo) {
        Long objetivo = inmueble.getIdInmueble();
        DatosInmuebleVista ficha = new DatosInmuebleVista(inmueble);
        List<ServicioVisitas.DiaDisponible> dias = usuario == null ? null
                : visitas.disponibilidad(inmueble, usuario.getIdUsuario(), ahora);
        boolean permiteResena = usuario != null && ficha.isVerificado()
                && resenas.inmueblesQuePuedeCalificar(usuario.getIdUsuario()).contains(objetivo);
        modelo.addAttribute("vistaActiva", "ficha");
        modelo.addAttribute("ficha", ficha);
        modelo.addAttribute("fotosFicha", ficha.getPortadaPublica() == null ? List.of() : archivos.consultarFotos(inmueble));
        modelo.addAttribute("turnosFicha", dias);
        if (dias != null) {
            var previa = (DatosReserva) modelo.getAttribute("datosVisita");
            modelo.addAttribute("diaVisitaPrevio", previa == null ? null : previa.diaIngresado());
        }
        modelo.addAttribute("puedeCalificar", permiteResena);
        modelo.addAttribute("resenasFicha", resenas.listarPublicas().stream()
                .filter(opinion -> objetivo.equals(opinion.getIdInmueble())).toList());
        if ("visita".equals(accion) && dias != null) {
            modelo.addAttribute("modalInicial", "modalVisita" + objetivo);
        } else if ("resena".equals(accion) && permiteResena) {
            modelo.addAttribute("modalInicial", "modalResena" + objetivo);
        }
        if (dias == null && modelo.containsAttribute("errorVisita")) {
            modelo.addAttribute("mensajeError", modelo.getAttribute("errorVisita"));
        }
        if (!permiteResena && modelo.containsAttribute("errorResena")) {
            modelo.addAttribute("mensajeError", modelo.getAttribute("errorResena"));
        }
    }

    private void prepararAgenda(String vista, Usuario usuario, OffsetDateTime ahora, Model modelo) {
        if (usuario == null) { return; }
        Long cuenta = usuario.getIdUsuario();
        modelo.addAttribute("ahora", ahora);
        if ("miscitas".equals(vista) || "agenda".equals(vista)) {
            modelo.addAttribute("estadosAlquiler", registrosAlquiler.estadosDeCuenta());
        }
        if ("miscitas".equals(vista)) {
            modelo.addAttribute("propuestasAlquiler", alquileres.listarRecibidas());
            var visitasPropias = visitas.listarPropias();
            var propias = visitasPropias.stream().map(ServicioVisitas.VisitaPropia::cita).toList();
            List<CitaVisita> activas = activas(propias, ahora);
            modelo.addAttribute("misCitasActivas", activas);
            modelo.addAttribute("misCitasHistorial", propias.stream().filter(cita -> !cita.estaActiva(ahora)).toList());
            modelo.addAttribute("detallesMisVisitas", visitasPropias.stream().filter(visita -> visita.datosAnuncio() != null)
                    .collect(Collectors.toMap(visita -> visita.cita().getIdCita(), ServicioVisitas.VisitaPropia::datosAnuncio)));
            modelo.addAttribute("cantidadCitasPropias", activas.size());
        } else if (Set.of("INQUILINO", "PROPIETARIO").contains(usuario.getRol())) {
            modelo.addAttribute("cantidadCitasPropias", visitas.contarPropiasActivas(cuenta, ahora));
        }
        if ("PROPIETARIO".equals(usuario.getRol())) {
            if ("agenda".equals(vista)) {
                List<CitaVisita> agenda = visitas.listarAgenda();
                List<CitaVisita> activas = activas(agenda, ahora);
                modelo.addAttribute("citasActivas", activas);
                modelo.addAttribute("citasHistorial", agenda.stream().filter(cita -> !cita.estaActiva(ahora)).toList());
                modelo.addAttribute("cantidadCitasAgenda", activas.size());
                var propios = inmuebles.listarParaCuenta().stream().map(DatosInmuebleVista::new).toList();
                modelo.addAttribute("inmueblesParaHorarios", propios.stream().filter(inmueble -> !inmueble.isAlquilado()).toList());
                var propuestas = alquileres.listarEnviadas();
                modelo.addAttribute("propuestasAlquiler", propuestas);
                Set<Long> ocupados = propuestas.stream().filter(propuesta -> propuesta.isPendiente())
                        .map(propuesta -> propuesta.getIdInmueble()).collect(Collectors.toSet());
                var disponibles = propios.stream().filter(DatosInmuebleVista::isVisitable)
                        .filter(inmueble -> !ocupados.contains(inmueble.getIdInmueble()))
                        .collect(Collectors.toMap(DatosInmuebleVista::getIdInmueble, inmueble -> inmueble));
                modelo.addAttribute("inmueblesParaAlquiler", disponibles);
            } else {
                modelo.addAttribute("cantidadCitasAgenda", visitas.contarAgendaActiva(cuenta, ahora));
            }
        }
    }

    private List<CitaVisita> activas(List<CitaVisita> citas, OffsetDateTime ahora) {
        return citas.stream().filter(cita -> cita.estaActiva(ahora))
                .sorted(Comparator.comparing(CitaVisita::getInicioVisita)).toList();
    }
}
