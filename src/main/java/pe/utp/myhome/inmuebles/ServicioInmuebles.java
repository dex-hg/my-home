package pe.utp.myhome.inmuebles;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.Validaciones;
import pe.utp.myhome.cuenta.RepositorioUsuarios;
import pe.utp.myhome.cuenta.Usuario;
import pe.utp.myhome.seguridad.ServicioSesion;
import pe.utp.myhome.visitas.ServicioVisitas;

@Service
public class ServicioInmuebles {
    public static final Set<String> SELLOS_APROBADOS = Set.of("PROPIETARIO VERIFICADO", "REPRESENTANTE AUTORIZADO");
    private static final Map<String, double[]> COORDENADAS = Map.of(
            "Bayóvar", new double[]{-11.9598, -76.9875}, "Campoy", new double[]{-12.0165, -76.9690},
            "Zárate", new double[]{-12.0225, -77.0010}, "Canto Grande", new double[]{-11.9752, -76.9942},
            "Las Flores", new double[]{-12.0085, -77.0040}, "Caja de Agua", new double[]{-12.0285, -77.0125},
            "Mangomarca", new double[]{-12.0110, -76.9810}, "San Carlos", new double[]{-11.9860, -76.9950});
    private static final String IMAGEN_PREDETERMINADA = "https://images.unsplash.com/photo-1502672260266-1c1ef2d93688?auto=format&fit=crop&w=800&q=80";
    private final RepositorioInmuebles inmuebles;
    private final RepositorioUsuarios usuarios;
    private final ServicioSesion sesiones;
    private final ServicioVisitas visitas;

    public ServicioInmuebles(RepositorioInmuebles inmuebles, RepositorioUsuarios usuarios, ServicioSesion sesiones,
                            ServicioVisitas visitas) {
        this.inmuebles = inmuebles;
        this.usuarios = usuarios;
        this.sesiones = sesiones;
        this.visitas = visitas;
    }

    @Transactional
    public Inmueble publicar(DatosPublicacion datos) {
        Usuario propietario = sesiones.exigirRol("PROPIETARIO");
        Inmueble nuevo = new Inmueble();
        nuevo.setIdPropietario(propietario.getIdUsuario());
        nuevo.setPropietarioNombre(propietario.getNombreCompleto());
        nuevo.setTitulo(Validaciones.texto(datos.titulo(), 5, 160, "título"));
        nuevo.setZonaSjl(Validaciones.opcion(datos.zonaSjl(), COORDENADAS.keySet(), "zona"));
        nuevo.setDireccionReferencia(Validaciones.texto(datos.direccionReferencia(), 8, 200, "dirección"));
        nuevo.setPrecioMensualSoles(importe(datos.precioMensualSoles(), false));
        nuevo.setGarantiaSoles(importe(datos.garantiaSoles(), true));
        Validaciones.numero(datos.areaM2(), 20, 500, "área");
        Validaciones.numero(datos.habitaciones(), 1, 10, "habitaciones");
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
        nuevo.setSelloVerificacion("PENDIENTE DE VALIDACIÓN");
        nuevo.setPromedioResenas(BigDecimal.ZERO);
        nuevo.setImagenUrl(imagen(datos.imagenUrl()));
        double[] coordenadas = COORDENADAS.get(datos.zonaSjl());
        nuevo.setLatitud(coordenadas[0]);
        nuevo.setLongitud(coordenadas[1]);
        return inmuebles.saveAndFlush(nuevo);
    }

    @Transactional(readOnly = true)
    public List<Inmueble> listarParaCuenta() {
        Usuario usuario = sesiones.actual();
        if (usuario == null) { return List.of(); }
        return "ADMIN".equals(usuario.getRol()) ? inmuebles.findAll()
                : inmuebles.listarDePropietario(usuario.getIdUsuario());
    }

    @Transactional
    public void decidir(Long identificador, String sello) {
        Usuario administrador = sesiones.exigirRol("ADMIN");
        Validaciones.identificador(identificador);
        Validaciones.opcion(sello, Set.of("PROPIETARIO VERIFICADO", "REPRESENTANTE AUTORIZADO", "RECHAZADO"), "decisión");
        Inmueble inmueble = inmuebles.buscarBloqueado(identificador).orElseThrow(ExcepcionOperacion::noEncontrado);
        if (SELLOS_APROBADOS.contains(sello) && inmueble.getIdPropietario() == null) {
            throw ExcepcionOperacion.conflicto("Primero debe conciliarse el propietario del inmueble heredado.");
        }
        inmueble.setSelloVerificacion(sello);
        inmueble.setIdRevisor(administrador.getIdUsuario());
        inmueble.setFechaRevision(java.time.OffsetDateTime.now(java.time.ZoneOffset.UTC));
        if ("RECHAZADO".equals(sello)) {
            visitas.cancelarPorRechazo(identificador, administrador.getIdUsuario());
        }
    }

    @Transactional
    public void asignarPropietario(Long identificador, Long idPropietario) {
        sesiones.exigirRol("ADMIN");
        Validaciones.identificador(identificador);
        Validaciones.identificador(idPropietario);
        Inmueble inmueble = inmuebles.buscarBloqueado(identificador).orElseThrow(ExcepcionOperacion::noEncontrado);
        Usuario propietario = usuarios.findById(idPropietario).orElseThrow(ExcepcionOperacion::noEncontrado);
        if (!"PROPIETARIO".equals(propietario.getRol()) || !"ACTIVO".equals(propietario.getEstadoCuenta())
                || inmueble.getIdPropietario() != null) { throw ExcepcionOperacion.conflicto("No puede asignarse este propietario."); }
        inmueble.setIdPropietario(idPropietario);
        inmueble.setPropietarioNombre(propietario.getNombreCompleto());
        inmueble.setSelloVerificacion("PENDIENTE DE VALIDACIÓN");
    }

    public static boolean aprobado(Inmueble inmueble) {
        return inmueble != null && inmueble.getSelloVerificacion() != null
                && SELLOS_APROBADOS.contains(inmueble.getSelloVerificacion());
    }

    public static boolean habilitadoParaVisitas(Inmueble inmueble) {
        return aprobado(inmueble) && inmueble.getIdPropietario() != null;
    }

    private BigDecimal importe(BigDecimal valor, boolean admiteCero) {
        if (valor == null || valor.signum() < 0 || (!admiteCero && valor.signum() == 0)
                || valor.compareTo(new BigDecimal("99999999.99")) > 0) {
            throw ExcepcionOperacion.datosInvalidos("El importe no es válido.");
        }
        try { return valor.setScale(2, RoundingMode.UNNECESSARY); }
        catch (ArithmeticException excepcion) { throw ExcepcionOperacion.datosInvalidos("Usa hasta dos decimales."); }
    }

    private String imagen(String valor) {
        if (valor == null || valor.isBlank()) { return IMAGEN_PREDETERMINADA; }
        try {
            URI uri = URI.create(valor);
            if (valor.length() > 2048 || !"https".equals(uri.getScheme()) || !"images.unsplash.com".equals(uri.getHost())
                    || uri.getUserInfo() != null || uri.getPort() != -1) { throw new IllegalArgumentException(); }
            return valor;
        } catch (IllegalArgumentException excepcion) { throw ExcepcionOperacion.datosInvalidos("La imagen no está permitida."); }
    }
}
