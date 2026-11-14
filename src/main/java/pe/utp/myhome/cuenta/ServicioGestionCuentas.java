package pe.utp.myhome.cuenta;

import java.io.Serializable;
import java.time.DateTimeException;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.compartido.Validaciones;
import pe.utp.myhome.cuenta.ServicioVerificacionesCorreo.CodigoInvalido;
import pe.utp.myhome.cuenta.ServicioVerificacionesCorreo.Emision;
import pe.utp.myhome.cuenta.VerificacionCorreo.Finalidad;
import pe.utp.myhome.seguridad.ServicioSesion;

@Service
public class ServicioGestionCuentas {
    private static final int TAMANO_PAGINA = 20;
    private final ServicioSesion sesiones;
    private final RepositorioUsuarios usuarios;
    private final RepositorioRoles roles;
    private final RepositorioInvitaciones invitaciones;
    private final ServicioVetosCuenta vetos;
    private final RepositorioVerificacionesCorreo intentos;
    private final ServicioVerificacionesCorreo verificaciones;

    enum Accion {
        CONCEDER(Finalidad.CONCEDER_ADMIN, "Se concedió el acceso administrativo operativo."),
        DESINVITAR(Finalidad.DESINVITAR, "Se retiró el acceso administrativo."),
        VETAR(Finalidad.VETAR_CUENTA, "Se aplicó el veto de la cuenta."),
        LEVANTAR(Finalidad.LEVANTAR_VETO, "Se levantó el veto de la cuenta.");

        private final Finalidad finalidad;
        private final String resultado;
        Accion(Finalidad finalidad, String resultado) {
            this.finalidad = finalidad;
            this.resultado = resultado;
        }
        String resultado() { return resultado; }
    }

    record Datos(Long cuenta, long version, Accion accion, OffsetDateTime vence, String motivo) implements Serializable {
        String objetivo() { return cuenta + ":" + version; }
    }
    record Pendiente(UUID id, Datos datos) implements Serializable { }
    record Inicio(Emision emision, Pendiente pendiente) { }
    record VistaCodigo(String asunto, String destino, String objetivo) { }
    public record Panel(Usuario cuenta, Page<Usuario> cuentas, Page<ServicioVetosCuenta.Decision> historial) { }

    ServicioGestionCuentas(ServicioSesion sesiones, RepositorioUsuarios usuarios, RepositorioRoles roles,
                          RepositorioInvitaciones invitaciones, ServicioVetosCuenta vetos,
                          RepositorioVerificacionesCorreo intentos, ServicioVerificacionesCorreo verificaciones) {
        this.sesiones = sesiones;
        this.usuarios = usuarios;
        this.roles = roles;
        this.invitaciones = invitaciones;
        this.vetos = vetos;
        this.intentos = intentos;
        this.verificaciones = verificaciones;
    }

    @Transactional(readOnly = true)
    public Panel consultar(Long identificador, String consulta, int numeroPagina) {
        sesiones.exigirPrincipal();
        Validaciones.numero(numeroPagina, 1, 1_000_000, "página");
        var pagina = PageRequest.of(numeroPagina - 1, TAMANO_PAGINA);
        if (identificador == null) {
            return new Panel(null, usuarios.buscarParaAdministrar(consulta.toLowerCase(Locale.ROOT), pagina), null);
        }
        Validaciones.identificador(identificador);
        Usuario cuenta = usuarios.findById(identificador).orElseThrow(ExcepcionOperacion::noEncontrado);
        return new Panel(cuenta, null, vetos.historial(identificador, pagina));
    }

    @Transactional
    Inicio iniciar(Long cuenta, Accion accion, String fecha, String motivo, String contrasena, Pendiente anterior) {
        Validaciones.identificador(cuenta);
        var administrador = sesiones.exigirPrincipal();
        var cuentas = sesiones.bloquearCuentas(administrador.getIdUsuario(), cuenta);
        sesiones.exigirSesionVigente(cuentas.primera());
        sesiones.comprobarContrasena(cuentas.primera(), contrasena);
        var ahora = OffsetDateTime.now();
        var datos = new Datos(cuenta, cuentas.segunda().getVersionAcceso(), accion,
                accion == Accion.VETAR ? leerVencimiento(fecha) : null,
                accion == Accion.VETAR ? Validaciones.texto(motivo, 3, 350, "motivo") : null);
        validar(cuentas.segunda(), datos, ahora);
        if (!cuentas.primera().isDosPasos()) {
            aplicar(cuentas.primera(), cuentas.segunda(), datos, ahora);
            return new Inicio(null, null);
        }
        Emision emision = verificaciones.iniciar(cuentas.primera(), anterior == null ? null : anterior.id(),
                accion.finalidad, cuentas.primera().getCorreo(), datos.objetivo());
        return new Inicio(emision, new Pendiente(emision.id(), datos));
    }

    @Transactional(readOnly = true)
    VistaCodigo pendiente(Pendiente pendiente) {
        var administrador = sesiones.exigirPrincipal();
        if (pendiente == null || !administrador.isDosPasos()) { return null; }
        var datos = pendiente.datos();
        var intento = verificaciones.consultar(pendiente.id(), administrador);
        if (intento == null || intento.finalidad() != datos.accion().finalidad
                || !Objects.equals(intento.objetivo(), datos.objetivo())) { return null; }
        return usuarios.findById(datos.cuenta()).filter(cuenta -> cuenta.getVersionAcceso() == datos.version())
                .map(cuenta -> new VistaCodigo(intento.finalidad().asunto(), intento.destino(), cuenta.getCorreo()))
                .orElse(null);
    }

    @Transactional
    Emision reenviar(Pendiente pendiente) {
        var cuentas = bloquearParaConfirmar(pendiente);
        var datos = pendiente.datos();
        validar(cuentas.segunda(), datos, OffsetDateTime.now());
        return verificaciones.reenviar(pendiente.id(), cuentas.primera(), datos.accion().finalidad);
    }

    @Transactional(noRollbackFor = CodigoInvalido.class)
    void confirmar(Pendiente pendiente, String codigo) {
        var cuentas = bloquearParaConfirmar(pendiente);
        var datos = pendiente.datos();
        var ahora = OffsetDateTime.now();
        validar(cuentas.segunda(), datos, ahora);
        verificaciones.consumir(pendiente.id(), cuentas.primera(), datos.accion().finalidad, codigo, datos.objetivo());
        aplicar(cuentas.primera(), cuentas.segunda(), datos, ahora);
    }

    private ServicioSesion.CuentasBloqueadas bloquearParaConfirmar(Pendiente pendiente) {
        var administrador = sesiones.exigirPrincipal();
        if (pendiente == null || !administrador.isDosPasos()) { throw verificaciones.sinIntento(); }
        var cuentas = sesiones.bloquearCuentas(administrador.getIdUsuario(), pendiente.datos().cuenta());
        sesiones.exigirSesionVigente(cuentas.primera());
        return cuentas;
    }

    private void validar(Usuario cuenta, Datos datos, OffsetDateTime ahora) {
        if (cuenta.isAdministradorPrincipal()) {
            throw ExcepcionOperacion.conflicto("La cuenta del administrador principal está protegida.");
        }
        if (cuenta.getVersionAcceso() != datos.version()) {
            throw ExcepcionOperacion.conflicto("La cuenta cambió. Revisa su estado y vuelve a confirmar.");
        }
        boolean administrador = "ADMIN".equals(cuenta.getRol());
        switch (datos.accion()) {
            case CONCEDER -> {
                if (administrador || !cuenta.accesoDisponible(ahora)) {
                    throw ExcepcionOperacion.conflicto("Selecciona una cuenta ordinaria activa para conceder acceso operativo.");
                }
            }
            case DESINVITAR -> {
                if (!administrador) { throw ExcepcionOperacion.conflicto("La cuenta ya no tiene acceso administrativo."); }
            }
            case VETAR -> {
                if (cuenta.estaVetado(ahora)) {
                    throw ExcepcionOperacion.conflicto("La cuenta ya tiene un veto vigente. Puedes consultar o levantar esa decisión.");
                }
                if (!datos.vence().isAfter(ahora)) {
                    throw ExcepcionOperacion.datosInvalidos("El vencimiento del veto debe ser posterior a la hora actual de Lima.");
                }
            }
            case LEVANTAR -> {
                if (!cuenta.estaVetado(ahora)) { throw ExcepcionOperacion.conflicto("La cuenta ya no tiene un veto vigente."); }
            }
        }
    }

    private void aplicar(Usuario administrador, Usuario cuenta, Datos datos, OffsetDateTime ahora) {
        switch (datos.accion()) {
            case CONCEDER -> cuenta.concederAdministracion(roles.buscarIdentificador("ADMIN"));
            case DESINVITAR -> {
                String ordinario = Objects.requireNonNullElse(cuenta.getRolAnterior(), "INQUILINO");
                cuenta.retirarAdministracion(ordinario, roles.buscarIdentificador(ordinario));
                invitaciones.revocarDelCreador(cuenta.getIdUsuario(), ahora);
            }
            case VETAR -> {
                vetos.aplicar(cuenta, administrador, datos.motivo(), ahora, datos.vence());
                invitaciones.revocarDelCreador(cuenta.getIdUsuario(), ahora);
            }
            case LEVANTAR -> vetos.levantar(cuenta, administrador, ahora);
        }
        intentos.invalidarDeCuenta(cuenta.getIdUsuario());
    }

    private OffsetDateTime leerVencimiento(String fecha) {
        if (fecha != null && fecha.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}")) {
            try {
                return LocalDateTime.parse(fecha).atZone(VetoCuenta.ZONA_LIMA).toOffsetDateTime();
            } catch (DateTimeException excepcion) {
                throw ExcepcionOperacion.datosInvalidos("Selecciona una fecha y hora de Lima válidas para el vencimiento.");
            }
        }
        throw ExcepcionOperacion.datosInvalidos("Selecciona una fecha y hora de Lima válidas para el vencimiento.");
    }
}
