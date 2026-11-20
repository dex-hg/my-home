package pe.utp.myhome.catalogo;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Component;
import org.springframework.ui.Model;
import pe.utp.myhome.archivos.ServicioArchivos;
import pe.utp.myhome.archivos.ServicioModeracionFotos;
import pe.utp.myhome.cuenta.RepositorioUsuarios;
import pe.utp.myhome.cuenta.ServicioGestionCuentas;
import pe.utp.myhome.cuenta.ServicioInvitaciones;
import pe.utp.myhome.inmuebles.DatosInmuebleVista;
import pe.utp.myhome.inmuebles.ServicioInmuebles;
import pe.utp.myhome.mensajes.ServicioReportesChat;
import pe.utp.myhome.resenas.ServicioResenas;
import pe.utp.myhome.seguridad.ServicioSesion;

@Component
public class PreparadorMesa {
    private final ServicioInmuebles inmuebles;
    private final ServicioResenas resenas;
    private final ServicioInvitaciones invitaciones;
    private final RepositorioUsuarios usuarios;
    private final ServicioSesion sesiones;
    private final ServicioArchivos archivos;
    private final ServicioGestionCuentas cuentas;
    private final ServicioModeracionFotos moderacion;
    private final ServicioReportesChat reportesChat;

    public PreparadorMesa(ServicioInmuebles inmuebles, ServicioResenas resenas, ServicioInvitaciones invitaciones,
                          RepositorioUsuarios usuarios, ServicioSesion sesiones, ServicioArchivos archivos,
                          ServicioGestionCuentas cuentas, ServicioModeracionFotos moderacion,
                          ServicioReportesChat reportesChat) {
        this.inmuebles = inmuebles;
        this.resenas = resenas;
        this.invitaciones = invitaciones;
        this.usuarios = usuarios;
        this.sesiones = sesiones;
        this.archivos = archivos;
        this.cuentas = cuentas;
        this.moderacion = moderacion;
        this.reportesChat = reportesChat;
    }

    public void preparar(String seccion, String estado, String consulta, Long cuenta, int pagina,
                         Long reporte, boolean resueltos, Model modelo) {
        sesiones.exigirRol("ADMIN");
        String activa = seccion != null && Set.of("anuncios", "contratos", "accesos", "cuentas", "reportes-chat").contains(seccion)
                ? seccion : "anuncios";
        if (modelo.containsAttribute("errorAcreditacion") || modelo.containsAttribute("resultadoAcreditacion")) { activa = "contratos"; }
        modelo.addAttribute("seccionAdmin", activa);
        modelo.addAttribute("reportesChatPendientes", reportesChat.contarPendientes());
        if ("reportes-chat".equals(activa)) {
            if (reporte == null) {
                modelo.addAttribute("bandejaReportesChat", reportesChat.moderacion(resueltos, pagina));
                modelo.addAttribute("reportesChatResueltos", resueltos);
            } else {
                modelo.addAttribute("expedienteChat", reportesChat.expediente(reporte));
            }
            return;
        }
        String busqueda = consulta == null ? "" : consulta.strip();
        if (busqueda.length() > 120) { busqueda = busqueda.substring(0, 120); }
        modelo.addAttribute("consultaAdmin", busqueda);
        if ("accesos".equals(activa)) {
            modelo.addAttribute("invitaciones", invitaciones.listar());
            modelo.addAttribute("administradores", usuarios.listarAdministradores());
            return;
        }
        if ("cuentas".equals(activa)) {
            modelo.addAttribute("gestionCuentas", cuentas.consultar(cuenta, busqueda, pagina));
            return;
        }
        var anuncios = inmuebles.listarParaCuenta().stream().map(DatosInmuebleVista::new).toList();
        if ("contratos".equals(activa)) {
            modelo.addAttribute("inmueblesAcreditables", anuncios.stream().filter(DatosInmuebleVista::isVerificado).toList());
            modelo.addAttribute("resenas", resenas.listarPublicas());
            return;
        }
        String filtro = estado != null && Set.of("pendientes", "aprobados", "rechazados", "todos").contains(estado) ? estado : "pendientes";
        if (modelo.containsAttribute("rechazoPrevio")) { filtro = "todos"; }
        String normalizada = busqueda.toLowerCase(Locale.ROOT);
        modelo.addAttribute("estadoAdmin", filtro);
        modelo.addAttribute("totalAnuncios", anuncios.size());
        modelo.addAttribute("totalPendientes", anuncios.stream().filter(item -> !item.isVerificado() && !item.isRechazado()).count());
        modelo.addAttribute("totalAprobados", anuncios.stream().filter(DatosInmuebleVista::isVerificado).count());
        modelo.addAttribute("totalRechazados", anuncios.stream().filter(DatosInmuebleVista::isRechazado).count());
        final String seleccionado = filtro;
        List<DatosInmuebleVista> visibles = anuncios.stream().filter(item -> switch (seleccionado) {
            case "aprobados" -> item.isVerificado();
            case "rechazados" -> item.isRechazado();
            case "pendientes" -> !item.isVerificado() && !item.isRechazado();
            default -> true;
        }).filter(item -> normalizada.isEmpty() || (item.getTitulo() + " " + item.getZonaSjl() + " " + item.getPropietarioNombre())
                .toLowerCase(Locale.ROOT).contains(normalizada))
                .sorted(Comparator.comparing(DatosInmuebleVista::getIdInmueble).reversed()).toList();
        modelo.addAttribute("anunciosRevision", visibles);
        modelo.addAttribute("fotosPendientesMesa", moderacion.pendientes());
        if (visibles.stream().anyMatch(DatosInmuebleVista::isSinPropietario)) {
            modelo.addAttribute("propietariosAsignables", usuarios.listarPropietariosActivos());
        }
        modelo.addAttribute("sustentosRevision", archivos.resumirSustentos(visibles.stream()
                .map(DatosInmuebleVista::getIdSustentoActual).filter(Objects::nonNull).toList()));
    }
}
