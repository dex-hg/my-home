package pe.utp.myhome.inmuebles;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.utp.myhome.alquileres.RepositorioAlquileres;
import pe.utp.myhome.archivos.ArchivosPreparados;
import pe.utp.myhome.archivos.ServicioArchivos;
import pe.utp.myhome.archivos.ServicioCotejoSustento;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.Validaciones;
import pe.utp.myhome.cuenta.Usuario;
import pe.utp.myhome.seguridad.ServicioSesion;
import pe.utp.myhome.notificaciones.ServicioNotificaciones;
import pe.utp.myhome.notificaciones.TipoNotificacion;
import pe.utp.myhome.visitas.ServicioVisitas;
import pe.utp.myhome.ubicaciones.TerritorioSjl;

@Service
public class ServicioInmuebles {
    private static final Set<String> SELLOS_APROBADOS = Set.of(
            Inmueble.APROBADO, "PROPIETARIO VERIFICADO", "REPRESENTANTE AUTORIZADO");
    private static final Set<String> ZONAS = Set.of("Bayóvar", "Campoy", "Zárate", "Canto Grande",
            "Las Flores", "Caja de Agua", "Mangomarca", "San Carlos");
    private final RepositorioInmuebles inmuebles;
    private final ServicioSesion sesiones;
    private final ServicioVisitas visitas;
    private final RepositorioHistorialAnuncios movimientos;
    private final ServicioNotificaciones notificaciones;
    private final TerritorioSjl territorio;
    private final ReglasUbicacion ubicaciones;
    private final ServicioArchivos archivos;
    private final ServicioCotejoSustento cotejo;
    private final RepositorioAlquileres alquileres;

    public ServicioInmuebles(RepositorioInmuebles inmuebles, ServicioSesion sesiones,
                            ServicioVisitas visitas, RepositorioHistorialAnuncios movimientos,
                            ServicioNotificaciones notificaciones, TerritorioSjl territorio, ReglasUbicacion ubicaciones,
                            ServicioArchivos archivos, RepositorioAlquileres alquileres, ServicioCotejoSustento cotejo) {
        this.inmuebles = inmuebles;
        this.sesiones = sesiones;
        this.visitas = visitas;
        this.movimientos = movimientos;
        this.notificaciones = notificaciones;
        this.territorio = territorio;
        this.ubicaciones = ubicaciones;
        this.archivos = archivos;
        this.alquileres = alquileres;
        this.cotejo = cotejo;
    }

    @Transactional
    public Inmueble publicar(DatosPublicacion datos) {
        return publicar(datos, ArchivosPreparados.VACIOS);
    }

    @Transactional
    public Inmueble publicar(DatosPublicacion datos, ArchivosPreparados carga) {
        Usuario propietario = sesiones.exigirRol("PROPIETARIO");
        Inmueble nuevo = new Inmueble();
        nuevo.setIdPropietario(propietario.getIdUsuario());
        nuevo.setPropietarioNombre(propietario.getNombreCompleto());
        aplicarDatos(nuevo, datos, true);
        nuevo.enviarARevision();
        nuevo.setPromedioResenas(BigDecimal.ZERO);
        inmuebles.saveAndFlush(nuevo);
        archivos.aplicar(nuevo, carga, true);
        cotejo.programar(nuevo);
        return nuevo;
    }

    private void aplicarDatos(Inmueble nuevo, DatosPublicacion datos, boolean primeraPublicacion) {
        if (datos == null) { throw ExcepcionOperacion.datosInvalidos("Completa los datos del anuncio."); }
        nuevo.setTitulo(Validaciones.texto(datos.titulo(), 5, 160, "título"));
        nuevo.setZonaSjl(Validaciones.opcion(datos.zonaSjl(), ZONAS, "zona"));
        nuevo.setDireccionReferencia(Validaciones.texto(datos.direccionReferencia(), 8, 200, "dirección"));
        nuevo.setPrecioMensualSoles(ImportesVivienda.validar(datos.precioMensualSoles(), false, "la renta"));
        nuevo.setGarantiaSoles(ImportesVivienda.validar(datos.garantiaSoles(), true, "la garantía"));
        DatosFichaVivienda ficha = !primeraPublicacion && datos.ficha() == null
                ? DatosFichaVivienda.desde(nuevo.getFichaVivienda()) : datos.ficha();
        nuevo.actualizarFicha(DatosFichaVivienda.validar(ficha, datos.areaM2(), datos.habitaciones(), primeraPublicacion));
        Validaciones.numero(datos.cantidadMaxHijos(), 0, 8, "hijos");
        Validaciones.numero(datos.cantidadMaxMascotas(), 0, 5, "mascotas");
        nuevo.setAreaM2(datos.areaM2());
        nuevo.setHabitaciones(datos.habitaciones());
        nuevo.setCantidadMaxHijos(datos.cantidadMaxHijos());
        nuevo.setCantidadMaxMascotas(datos.cantidadMaxMascotas());
        nuevo.setAceptaMascotas(datos.cantidadMaxMascotas() > 0);
        nuevo.setEspeciePermitida(Validaciones.opcion(datos.especiePermitida(),
                Set.of("Perros y Gatos", "Solo Perros", "Solo Gatos", "Sin mascotas"), "mascotas"));
        if ((datos.cantidadMaxMascotas() == 0) != "Sin mascotas".equals(datos.especiePermitida())) {
            throw ExcepcionOperacion.datosInvalidos("La cantidad y el tipo de mascotas no coinciden.");
        }
        String perfil = Validaciones.opcion(datos.perfilFamiliar(),
                Set.of(Inmueble.PERFIL_FAMILIAR, Inmueble.PERFIL_SIN_HIJOS), "perfil familiar");
        if (Inmueble.PERFIL_FAMILIAR.equals(perfil) != (datos.cantidadMaxHijos() > 0)) {
            throw ExcepcionOperacion.datosInvalidos("La cantidad de hijos debe coincidir con el perfil familiar seleccionado.");
        }
        nuevo.setPerfilFamiliar(perfil);
        nuevo.setTipoAcreditacion(Validaciones.opcion(datos.tipoAcreditacion(), Set.of(
                "Partida Registral SUNARP", "Carta Poder Legalizada + Recibo", "Hoja Resumen PU Municipal"), "acreditación"));
        nuevo.setCodigoDocumento(Validaciones.texto(datos.codigoDocumento(), 4, 60, "documento"));
        nuevo.setReglaAreasComunes(Validaciones.texto(datos.reglaAreasComunes(), 6, 220, "normas"));
        nuevo.setTipoOperacion(Validaciones.opcion(datos.tipoOperacion(), Set.of("Alquiler", "Alquiler Temporal"), "operación"));
        if (datos.imagenUrl() != null && !datos.imagenUrl().isBlank() && !datos.imagenUrl().equals(nuevo.getImagenUrl())) {
            throw ExcepcionOperacion.datosInvalidos("Sube la fotografía del inmueble como archivo JPG, PNG o WebP.");
        }
        territorio.validar(datos.latitud(), datos.longitud(), datos.confirmarUbicacion());
        nuevo.setLatitud(datos.latitud());
        nuevo.setLongitud(datos.longitud());
        nuevo.setUbicacionConfirmada(true);
    }

    @Transactional(readOnly = true)
    public Inmueble cargarParaCorregir(Long identificador) {
        Usuario propietario = sesiones.exigirRol("PROPIETARIO");
        Validaciones.identificador(identificador);
        Inmueble inmueble = inmuebles.findById(identificador).orElseThrow(ExcepcionOperacion::noEncontrado);
        exigirCorreccion(inmueble, propietario);
        return inmueble;
    }

    @Transactional
    public void reenviar(Long identificador, Long version, DatosPublicacion datos) {
        reenviar(identificador, version, datos, ArchivosPreparados.VACIOS);
    }

    @Transactional
    public void reenviar(Long identificador, Long version, DatosPublicacion datos, ArchivosPreparados carga) {
        Usuario propietario = sesiones.exigirRol("PROPIETARIO");
        Inmueble inmueble = bloquearParaRevision(identificador);
        exigirCorreccion(inmueble, propietario);
        exigirVersion(inmueble, version);
        String tipoAnterior = inmueble.getTipoAcreditacion();
        String codigoAnterior = inmueble.getCodigoDocumento();
        if (datos == null) { throw ExcepcionOperacion.datosInvalidos("Completa los datos del anuncio."); }
        var ubicacion = new DatosUbicacion(datos.latitud(), datos.longitud(), datos.confirmarUbicacion(), datos.direccionReferencia());
        if (ubicaciones.corregir(inmueble, ubicacion) && alquileres.buscarVigente(identificador).isPresent()) {
            throw ExcepcionOperacion.conflicto("Resuelve la propuesta de alquiler antes de cambiar la ubicación.");
        }
        aplicarDatos(inmueble, datos, false);
        boolean conservarSustento = Objects.equals(tipoAnterior, inmueble.getTipoAcreditacion())
                && Objects.equals(codigoAnterior, inmueble.getCodigoDocumento());
        archivos.aplicar(inmueble, carga, conservarSustento);
        cotejo.programar(inmueble);
        inmueble.enviarARevision();
        movimientos.save(new EventoAnuncio(inmueble, propietario, "REENVIADO", null, OffsetDateTime.now(ZoneOffset.UTC)));
        inmuebles.saveAndFlush(inmueble);
    }

    @Transactional(readOnly = true)
    public void comprobarEdicionArchivos(Long identificador, Long version) {
        Usuario propietario = sesiones.exigirRol("PROPIETARIO");
        Validaciones.identificador(identificador);
        Inmueble inmueble = inmuebles.findById(identificador).orElseThrow(ExcepcionOperacion::noEncontrado);
        exigirEdicionArchivos(inmueble, propietario, version);
    }

    @Transactional
    public boolean actualizarArchivos(Long identificador, Long version, ArchivosPreparados carga) {
        Usuario propietario = sesiones.exigirRol("PROPIETARIO");
        Inmueble inmueble = bloquearParaRevision(identificador);
        exigirEdicionArchivos(inmueble, propietario, version);
        Long sustentoAnterior = inmueble.getIdSustentoActual();
        if (!archivos.aplicar(inmueble, carga, true)) { return false; }
        boolean cambioSustento = !Objects.equals(sustentoAnterior, inmueble.getIdSustentoActual());
        if (cambioSustento) {
            inmueble.enviarARevision();
            cotejo.programar(inmueble);
        }
        movimientos.save(new EventoAnuncio(inmueble, propietario, "ARCHIVOS",
                cambioSustento ? "El sustento cambió y el anuncio volvió a revisión." : "Se actualizó la selección de fotografías.",
                OffsetDateTime.now(ZoneOffset.UTC)));
        return true;
    }

    private void exigirEdicionArchivos(Inmueble inmueble, Usuario propietario, Long version) {
        if (!propietario.getIdUsuario().equals(inmueble.getIdPropietario())) { throw ExcepcionOperacion.noEncontrado(); }
        exigirVersion(inmueble, version);
        if (!inmueble.estaDisponible() || alquileres.buscarVigente(inmueble.getIdInmueble()).isPresent()) {
            throw ExcepcionOperacion.conflicto("Resuelve la propuesta de alquiler antes de cambiar los archivos. Un inmueble alquilado no admite cambios.");
        }
        if (Inmueble.RECHAZADO.equals(inmueble.getSelloVerificacion())) {
            throw ExcepcionOperacion.conflicto("Usa «Corregir y reenviar» para actualizar los archivos de un anuncio rechazado.");
        }
    }

    private void exigirCorreccion(Inmueble inmueble, Usuario propietario) {
        if (!propietario.getIdUsuario().equals(inmueble.getIdPropietario())) { throw ExcepcionOperacion.noEncontrado(); }
        if (!Inmueble.RECHAZADO.equals(inmueble.getSelloVerificacion()) || !inmueble.estaDisponible()) {
            throw ExcepcionOperacion.conflicto("Solo puedes corregir anuncios rechazados de inmuebles disponibles.");
        }
    }

    static void exigirVersion(Inmueble inmueble, Long version) {
        if (version == null || version < 0) { throw ExcepcionOperacion.datosInvalidos("La versión del anuncio no es válida."); }
        if (!version.equals(inmueble.getVersion())) {
            throw ExcepcionOperacion.conflicto("El anuncio cambió desde que lo abriste. Revisa sus datos actuales antes de continuar.");
        }
    }

    public record HistorialAnuncio(Inmueble inmueble, List<EventoAnuncio> eventos) { }

    @Transactional(readOnly = true)
    public HistorialAnuncio consultarHistorial(Long identificador) {
        Usuario usuario = sesiones.exigirUsuario();
        Validaciones.identificador(identificador);
        Inmueble inmueble = inmuebles.findById(identificador).orElseThrow(ExcepcionOperacion::noEncontrado);
        if (!"ADMIN".equals(usuario.getRol()) && !usuario.getIdUsuario().equals(inmueble.getIdPropietario())) {
            throw ExcepcionOperacion.noEncontrado();
        }
        return new HistorialAnuncio(inmueble, movimientos.listarDeInmueble(identificador));
    }

    @Transactional(readOnly = true)
    public List<Inmueble> listarParaCuenta() {
        Usuario usuario = sesiones.actual();
        if (usuario == null) { return List.of(); }
        return "ADMIN".equals(usuario.getRol()) ? inmuebles.findAll()
                : inmuebles.listarDePropietario(usuario.getIdUsuario());
    }

    @Transactional
    public void aprobar(Long identificador, String sello) {
        aprobar(identificador, sello, null);
    }

    @Transactional
    public boolean aprobar(Long identificador, String sello, Long version) {
        Usuario administrador = sesiones.exigirRol("ADMIN");
        String selloAprobado = sello == null ? Inmueble.APROBADO : Validaciones.opcion(sello, SELLOS_APROBADOS, "sello");
        Inmueble inmueble = bloquearParaRevision(identificador);
        if (inmueble.getIdPropietario() == null) {
            throw ExcepcionOperacion.conflicto("Primero debe conciliarse el propietario del inmueble heredado.");
        }
        if ((sello == null && aprobado(inmueble)) || selloAprobado.equals(inmueble.getSelloVerificacion())) {
            return inmuebles.estaPublicado(identificador);
        }
        if (version != null) { exigirVersion(inmueble, version); }
        registrarRevision(inmueble, selloAprobado, null, administrador);
        return inmuebles.estaPublicado(identificador);
    }

    @Transactional
    public void rechazar(Long identificador, String motivo) {
        rechazar(identificador, motivo, null);
    }

    @Transactional
    public void rechazar(Long identificador, String motivo, Long version) {
        Usuario administrador = sesiones.exigirRol("ADMIN");
        String motivoValidado = Validaciones.texto(motivo, 3, Inmueble.LONGITUD_MOTIVO_RECHAZO, "motivo del rechazo");
        if (motivoValidado.codePoints().allMatch(caracter -> Character.isWhitespace(caracter) || Character.isSpaceChar(caracter))) {
            throw ExcepcionOperacion.datosInvalidos("Escribe el motivo del rechazo.");
        }
        Inmueble inmueble = bloquearParaRevision(identificador);
        if (Inmueble.RECHAZADO.equals(inmueble.getSelloVerificacion()) && inmueble.getMotivoRechazo() != null) {
            if (motivoValidado.equals(inmueble.getMotivoRechazo())) { return; }
            throw ExcepcionOperacion.conflicto("El anuncio ya fue rechazado. Revisa el motivo registrado.");
        }
        if (version != null) { exigirVersion(inmueble, version); }
        registrarRevision(inmueble, Inmueble.RECHAZADO, motivoValidado, administrador);
        visitas.cancelarPorRechazo(identificador, administrador.getIdUsuario());
    }

    private Inmueble bloquearParaRevision(Long identificador) {
        Validaciones.identificador(identificador);
        return inmuebles.buscarBloqueado(identificador).orElseThrow(ExcepcionOperacion::noEncontrado);
    }

    private void registrarRevision(Inmueble inmueble, String estado, String motivo, Usuario administrador) {
        boolean rechazado = Inmueble.RECHAZADO.equals(estado);
        if (!rechazado) { inmueble.fijarReferencia(); }
        inmueble.setSelloVerificacion(estado);
        inmueble.setMotivoRechazo(motivo);
        inmueble.setIdRevisor(administrador.getIdUsuario());
        inmueble.setFechaRevision(OffsetDateTime.now(ZoneOffset.UTC));
        EventoAnuncio evento = movimientos.save(new EventoAnuncio(inmueble, administrador,
                rechazado ? "RECHAZADO" : "APROBADO", motivo, inmueble.getFechaRevision()));
        if (!rechazado && inmueble.isCorreccionUbicacionPendiente()) {
            visitas.actualizarDireccionPorCorreccion(inmueble, evento.getIdEvento());
        }
        inmueble.finalizarCorreccionUbicacion();
        if (inmueble.getIdPropietario() != null) {
            notificaciones.registrar(inmueble.getIdPropietario(),
                    rechazado ? TipoNotificacion.ANUNCIO_RECHAZADO : TipoNotificacion.ANUNCIO_APROBADO,
                    evento.getIdEvento(), inmueble.getIdInmueble(), "Tu anuncio «" + inmueble.getTitulo() + "» fue "
                            + (rechazado ? "rechazado. Consulta el motivo y su seguimiento en el historial."
                                         : "aprobado. Consulta la decisión en el historial."), rechazado ? null : inmueble.getTitulo());
        }
    }

    @Transactional
    public void asignarPropietario(Long identificador, Long idPropietario, Long version) {
        sesiones.exigirRol("ADMIN");
        Validaciones.identificador(identificador);
        Validaciones.identificador(idPropietario);
        Inmueble inmueble = inmuebles.buscarBloqueado(identificador).orElseThrow(ExcepcionOperacion::noEncontrado);
        exigirVersion(inmueble, version);
        Usuario propietario = sesiones.bloquearCuenta(idPropietario);
        if (!"PROPIETARIO".equals(propietario.getRol()) || !propietario.accesoDisponible(OffsetDateTime.now())
                || inmueble.getIdPropietario() != null) { throw ExcepcionOperacion.conflicto("No puede asignarse este propietario."); }
        inmueble.setIdPropietario(idPropietario);
        inmueble.setPropietarioNombre(propietario.getNombreCompleto());
        inmueble.setSelloVerificacion("PENDIENTE DE VALIDACIÓN");
        inmueble.setMotivoRechazo(null);
        cotejo.programar(inmueble);
    }

    public static boolean aprobado(Inmueble inmueble) {
        return inmueble != null && inmueble.getSelloVerificacion() != null
                && SELLOS_APROBADOS.contains(inmueble.getSelloVerificacion());
    }

    public static boolean habilitadoParaVisitas(Inmueble inmueble) {
        return ofertaAprobada(inmueble) && !inmueble.isPausado() && tieneDatosPublicos(inmueble);
    }

    public static boolean ofertaAprobada(Inmueble inmueble) {
        return aprobado(inmueble) && inmueble.getIdPropietario() != null && inmueble.estaDisponible();
    }

    static boolean tieneDatosPublicos(Inmueble inmueble) {
        return inmueble.getTitulo() != null && inmueble.getZonaSjl() != null
                && inmueble.getPrecioMensualSoles() != null && inmueble.getPrecioMensualSoles().signum() > 0
                && inmueble.getHabitaciones() != null && inmueble.getAreaM2() != null;
    }

    public static boolean titularHabilitado(Usuario propietario, OffsetDateTime ahora) {
        return "PROPIETARIO".equals(propietario.getRol()) && propietario.accesoDisponible(ahora);
    }
}
