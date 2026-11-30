package pe.utp.myhome.seguridad;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartHttpServletRequest;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.util.WebUtils;
import pe.utp.myhome.archivos.ArchivosPreparados;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.visitas.CalendarioVisitas;
import static java.util.Map.entry;

@Component
public class ControlCampos implements HandlerInterceptor, WebMvcConfigurer {
    private static final Set<String> FRANJAS_SEMANALES = Set.of("lunes.inicios", "lunes.fines", "martes.inicios", "martes.fines",
            "miercoles.inicios", "miercoles.fines", "jueves.inicios", "jueves.fines", "viernes.inicios", "viernes.fines",
            "sabado.inicios", "sabado.fines", "domingo.inicios", "domingo.fines");
    private static final Set<String> FRANJAS_EXCEPCION = Set.of("franjas.inicios", "franjas.fines");
    private static final Set<String> CAMPOS_FICHA = Set.of("ficha.tipoVivienda", "ficha.banos", "ficha.banoCuarto",
            "ficha.espaciosCompartidos", "ficha.mantenimientoSoles", "ficha.adelantoSoles", "ficha.fechaDisponible",
            "ficha.cobroAgua", "ficha.importeAgua", "ficha.cobroLuz", "ficha.importeLuz", "ficha.cobroInternet",
            "ficha.importeInternet", "ficha.cobroGas", "ficha.importeGas");
    private static final Map<String, Set<String>> CAMPOS = Map.ofEntries(
            entry("/admin/aprobar", Set.of("idInmueble", "versionInmueble", "sello")),
            entry("/admin/rechazar", Set.of("idInmueble", "versionInmueble", "motivo")),
            entry("/admin/inmuebles/asignar", Set.of("idInmueble", "idPropietario", "versionInmueble")),
            entry("/activar-acceso", Set.of("token", "dni", "contrasena", "confirmacion")),
            entry("/activar-acceso/enlace", Set.of("token")),
            entry("/admin/invitaciones", Set.of("correo", "contrasenaActual")),
            entry("/admin/invitaciones/revocar", Set.of("idInvitacion", "contrasenaActual")),
            entry("/admin/invitaciones/codigo", Set.of("codigo")),
            entry("/admin/invitaciones/codigo/reenviar", Set.of()),
            entry("/admin/resenas/eliminar", Set.of("idResena")),
            entry("/admin/resenas/acreditar", Set.of("idInmueble", "idInquilino", "codigoContrato", "observacion")),
            entry("/admin/resenas/acreditar-formulario", Set.of("idInmueble", "correoInquilino", "codigoContrato", "observacion")),
            entry("/admin/cuentas/accion", Set.of("cuenta", "operacion", "vencimiento", "motivo", "contrasenaActual")),
            entry("/admin/cuentas/codigo", Set.of("intento", "codigo")),
            entry("/admin/cuentas/codigo/reenviar", Set.of("intento")),
            entry("/login", Set.of("correo", "password", "regreso", "aviso")),
            entry("/login/codigo", Set.of("codigo")),
            entry("/login/codigo/reenviar", Set.of()),
            entry("/logout", Set.of()),
            entry("/recuperar-contrasena", Set.of("correo")),
            entry("/recuperar-contrasena/enlace", Set.of("token")),
            entry("/recuperar-contrasena/nueva", Set.of("nueva", "confirmacion")),
            entry("/cuenta/seguridad/codigo/iniciar", Set.of("accion", "actual", "nuevoCorreo")),
            entry("/cuenta/seguridad/codigo", Set.of("codigo")),
            entry("/cuenta/seguridad/codigo/reenviar", Set.of()),
            entry("/cuenta/avisos-correo", Set.of("visitas", "anuncios", "alquileres", "busquedas")),
            entry("/cuenta/contrasena", Set.of("actual", "nueva", "confirmacion")),
            entry("/cuenta/contacto", Set.of("telefono")),
            entry("/inmuebles/ubicacion", Set.of("idInmueble", "versionInmueble", "latitud", "longitud", "confirmarUbicacion", "direccionReferencia")),
            entry("/admin/fotos/decidir", Set.of("idInmueble", "idRevision", "accion", "motivo")),
            entry("/admin/sustentos/cotejar", Set.of("idInmueble")),
            entry("/inmuebles/archivos", Set.of("idInmueble", "versionInmueble", "retirarFoto", "portadaFoto")),
            entry("/registro", Set.of("correo", "password", "dni", "rol", "regreso")),
            entry("/alquileres/proponer", Set.of("idCita", "versionInmueble", "fechaInicio", "fechaFin", "condiciones")),
            entry("/alquileres/aceptar", Set.of("idPropuesta")),
            entry("/alquileres/rechazar", Set.of("idPropuesta")),
            entry("/alquileres/retirar", Set.of("idPropuesta")),
            entry("/alquileres/finalizar", Set.of("idPropuesta")),
            entry("/alquileres/fechas", Set.of("idPropuesta", "fechaInicio", "fechaFin")),
            entry(ProteccionCargas.RUTA_CONTRATO, Set.of("idPropuesta")),
            entry("/mensajes/enviar", Set.of("inmueble", "conversacion", "contenido", "regreso")),
            entry("/mensajes/{conversacion}/hilo", Set.of("antes")),
            entry("/mensajes/reportar", Set.of("conversacion", "mensaje", "motivo")),
            entry("/admin/reportes-chat/resolver", Set.of("reporte", "decision")),
            entry("/notificaciones/abrir", Set.of("idNotificacion")),
            entry("/notificaciones/leer", Set.of("idNotificacion", "soloNoLeidas", "pagina")),
            entry("/notificaciones/leer-todas", Set.of("soloNoLeidas")),
            entry("/inmuebles/datos-ficha", conFicha("idInmueble", "versionInmueble", "areaM2", "habitaciones")),
            entry("/inmuebles/vigencia", Set.of("idInmueble", "versionInmueble", "operacion", "regreso")),
            entry("/favoritos/cambiar", Set.of("idInmueble", "guardar", "regreso")),
            entry("/busquedas/guardar", Set.of("idBusqueda", "versionBusqueda", "nombre", "ruta", "alertas", "desdeCatalogo")),
            entry("/busquedas/alertas", Set.of("idBusqueda", "alertas")),
            entry("/busquedas/eliminar", Set.of("idBusqueda")),
            entry("/publicar", conFicha("titulo", "zonaSjl", "direccionReferencia", "precioMensualSoles", "garantiaSoles",
                    "areaM2", "habitaciones", "propietarioNombre", "tipoAcreditacion", "codigoDocumento",
                    "perfilFamiliar", "cantidadMaxHijos", "cantidadMaxMascotas", "especiePermitida",
                    "tipoOperacion", "imagenUrl", "reglaAreasComunes", "latitud", "longitud", "confirmarUbicacion", "portadaFoto")),
            entry("/inmuebles/reenviar", conFicha("idInmueble", "versionInmueble", "titulo", "zonaSjl", "direccionReferencia",
                    "precioMensualSoles", "garantiaSoles", "areaM2", "habitaciones", "tipoAcreditacion", "codigoDocumento",
                    "perfilFamiliar", "cantidadMaxHijos", "cantidadMaxMascotas", "especiePermitida", "tipoOperacion",
                    "imagenUrl", "reglaAreasComunes", "latitud", "longitud", "confirmarUbicacion", "retirarFoto", "portadaFoto")),
            entry("/visitas/agendar", Set.of("idInmueble", "tituloInmueble", "direccionInmueble", "nombreInquilino",
                    "dniInquilino", "telefonoInquilino", "fechaHoraVisita", "conPareja", "tieneHijos",
                    "cantidadHijosCita", "tieneMascotas", "cantidadMascotasCita", "regreso")),
            entry("/visitas/disponibilidad/semana", Set.of("idInmueble", "version", "modalidad")),
            entry("/visitas/disponibilidad/excepcion", Set.of("idInmueble", "version", "fecha", "modalidad")),
            entry("/visitas/cancelar", Set.of("idCita", "origen")),
            entry("/resenas/publicar", Set.of("idInmueble", "tituloInmueble", "nombreAutor", "codigoContratoCerrado",
                    "ptsComunicacion", "ptsVeracidadFotos", "ptsTratoMascotas", "ptsInstalaciones",
                    "ptsSeguridadRuidoSjl", "ptsCumplimiento", "comentario", "regreso")));

    private static Set<String> conFicha(String... otros) {
        var campos = new HashSet<>(CAMPOS_FICHA);
        campos.addAll(Set.of(otros));
        return Set.copyOf(campos);
    }

    @Override
    public void addInterceptors(InterceptorRegistry registro) { registro.addInterceptor(this); }

    @Override
    public boolean preHandle(HttpServletRequest solicitud, HttpServletResponse respuesta, Object manejador) {
        if (!"POST".equals(solicitud.getMethod())) { return true; }
        if (solicitud.getQueryString() != null) {
            throw ExcepcionOperacion.datosInvalidos("Envía los datos en el cuerpo del formulario.");
        }
        if (!(solicitud.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE) instanceof String ruta)) { return true; }
        Set<String> permitidos = CAMPOS.get(ruta);
        if (permitidos != null) {
            solicitud.getParameterMap().forEach((nombre, valores) -> {
                boolean franja = switch (ruta) {
                    case "/visitas/disponibilidad/semana" -> FRANJAS_SEMANALES.contains(nombre);
                    case "/visitas/disponibilidad/excepcion" -> FRANJAS_EXCEPCION.contains(nombre);
                    default -> false;
                };
                int maximo = "retirarFoto".equals(nombre) ? ArchivosPreparados.MAXIMO_FOTOS
                        : franja ? CalendarioVisitas.MAXIMO_FRANJAS_POR_DIA : 1;
                if ((!franja && !permitidos.contains(nombre) && !"_csrf".equals(nombre)) || valores.length < 1 || valores.length > maximo) {
                    throw ExcepcionOperacion.datosInvalidos("El formulario contiene campos no permitidos o repetidos.");
                }
            });
            var multipart = WebUtils.getNativeRequest(solicitud, MultipartHttpServletRequest.class);
            if (multipart != null) {
                multipart.getMultiFileMap().forEach((nombre, archivos) -> {
                    boolean contrato = ProteccionCargas.RUTA_CONTRATO.equals(ruta);
                    int maximo = contrato ? ("contrato".equals(nombre) ? 1 : 0)
                            : !ProteccionCargas.RUTAS_ANUNCIOS.contains(ruta) ? 0
                            : "sustento".equals(nombre) ? 1 : "fotos".equals(nombre) ? ArchivosPreparados.MAXIMO_FOTOS : 0;
                    if (archivos.size() > maximo) {
                        throw ExcepcionOperacion.datosInvalidos(contrato ? "Adjunta un solo PDF en el campo Contrato."
                                : "Adjunta como máximo un PDF y " + ArchivosPreparados.MAXIMO_FOTOS
                                        + " fotografías en los campos indicados.");
                    }
                });
            }
        }
        return true;
    }
}
