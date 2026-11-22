package pe.utp.myhome.catalogo;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import pe.utp.myhome.cuenta.RepositorioUsuarios;
import pe.utp.myhome.inmuebles.RepositorioInmuebles;
import pe.utp.myhome.notificaciones.ServicioNotificaciones;
import pe.utp.myhome.notificaciones.TipoNotificacion;
import pe.utp.myhome.visitas.CalendarioVisitas;

@Component
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class ProcesadorCoincidencias {
    private static final Logger REGISTRO = LoggerFactory.getLogger(ProcesadorCoincidencias.class);
    private static final int TAMANO_LOTE = 50;
    private final RepositorioBusquedas busquedas;
    private final ServicioBusquedas servicio;
    private final RepositorioInmuebles inmuebles;
    private final RepositorioUsuarios usuarios;
    private final ServicioNotificaciones notificaciones;
    private final TransactionTemplate transaccion;
    private long ultimaCuenta;

    ProcesadorCoincidencias(RepositorioBusquedas busquedas, ServicioBusquedas servicio, RepositorioInmuebles inmuebles,
                          RepositorioUsuarios usuarios, ServicioNotificaciones notificaciones,
                          PlatformTransactionManager gestor) {
        this.busquedas = busquedas;
        this.servicio = servicio;
        this.inmuebles = inmuebles;
        this.usuarios = usuarios;
        this.notificaciones = notificaciones;
        transaccion = new TransactionTemplate(gestor);
    }

    @Scheduled(fixedDelayString = "${myhome.busquedas.intervalo:PT1M}", initialDelayString = "${myhome.busquedas.intervalo:PT1M}")
    public synchronized void procesar() {
        var cuentas = busquedas.cuentasConAlertas(ultimaCuenta, PageRequest.of(0, TAMANO_LOTE));
        ultimaCuenta = cuentas.size() < TAMANO_LOTE ? 0L : cuentas.getLast();
        for (Long cuenta : cuentas) {
            try {
                transaccion.executeWithoutResult(estado -> avisar(cuenta));
            } catch (RuntimeException excepcion) {
                REGISTRO.warn("No se pudo procesar un lote de coincidencias para una cuenta ({})",
                        excepcion.getClass().getSimpleName());
            }
        }
    }

    private void avisar(Long cuenta) {
        // La cuenta serializa el aviso del mismo anuncio entre instancias y los cambios a sus búsquedas.
        var usuario = usuarios.buscarBloqueado(cuenta).orElse(null);
        if (usuario == null || !usuario.accesoDisponible(CalendarioVisitas.ahora())) { return; }
        var filtros = servicio.filtrosConAlertas(cuenta);
        if (filtros.isEmpty()) { return; }
        for (var inmueble : inmuebles.listarPublicosSinAviso(cuenta, TipoNotificacion.COINCIDENCIA_BUSQUEDA)) {
            long cantidad = filtros.stream().filter(criterio -> criterio.coincide(inmueble)).count();
            if (cantidad > 0) {
                notificaciones.registrar(cuenta, TipoNotificacion.COINCIDENCIA_BUSQUEDA, inmueble.getIdInmueble(),
                        cantidad == 1 ? "Un anuncio coincide con una de tus búsquedas guardadas."
                                : "Un anuncio coincide con " + cantidad + " de tus búsquedas guardadas.");
            }
        }
    }
}
