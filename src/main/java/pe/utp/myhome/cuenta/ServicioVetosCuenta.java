package pe.utp.myhome.cuenta;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import pe.utp.myhome.alquileres.ServicioAlquileres;
import pe.utp.myhome.compartido.ExcepcionOperacion;
import pe.utp.myhome.notificaciones.ServicioNotificaciones;
import pe.utp.myhome.notificaciones.TipoNotificacion;
import pe.utp.myhome.visitas.ServicioVisitas;

@Service
public class ServicioVetosCuenta {
    private final RepositorioVetosCuenta vetos;
    private final RepositorioUsuarios usuarios;
    private final ServicioVisitas visitas;
    private final ServicioAlquileres alquileres;
    private final ServicioNotificaciones avisos;

    public record Decision(VetoCuenta veto, String responsable, String levanto) { }

    ServicioVetosCuenta(RepositorioVetosCuenta vetos, RepositorioUsuarios usuarios, ServicioVisitas visitas,
                        ServicioAlquileres alquileres, ServicioNotificaciones avisos) {
        this.vetos = vetos;
        this.usuarios = usuarios;
        this.visitas = visitas;
        this.alquileres = alquileres;
        this.avisos = avisos;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    void aplicar(Usuario cuenta, Usuario responsable, String motivo, OffsetDateTime ahora, OffsetDateTime vence) {
        var veto = vetos.save(new VetoCuenta(cuenta.getIdUsuario(), responsable.getIdUsuario(), motivo, ahora, vence));
        cuenta.vetarHasta(vence);
        visitas.cancelarPorVeto(cuenta.getIdUsuario(), veto.getIdVeto(), responsable.getIdUsuario(), ahora);
        alquileres.retirarPorVeto(cuenta.getIdUsuario(), veto.getIdVeto(), ahora);
        avisos.registrar(cuenta.getIdUsuario(), TipoNotificacion.CUENTA_VETADA, veto.getIdVeto(), veto.mensaje());
    }

    @Transactional(propagation = Propagation.MANDATORY)
    void levantar(Usuario cuenta, Usuario responsable, OffsetDateTime ahora) {
        var veto = vetos.findFirstByIdCuentaAndLevantadoEnIsNullAndVenceEnAfterOrderByIdVetoDesc(cuenta.getIdUsuario(), ahora)
                .orElseThrow(() -> ExcepcionOperacion.conflicto("La cuenta ya no tiene un veto vigente."));
        veto.levantar(responsable.getIdUsuario(), ahora);
        cuenta.levantarVeto();
    }

    Page<Decision> historial(Long cuenta, Pageable pagina) {
        var historial = vetos.findByIdCuentaOrderByIdVetoDesc(cuenta, pagina);
        var identificadores = historial.stream().flatMap(veto -> Stream.of(veto.getIdResponsable(), veto.getIdLevanto()))
                .filter(Objects::nonNull).distinct().toList();
        Map<Long, Usuario> responsables = usuarios.findAllById(identificadores).stream()
                .collect(Collectors.toMap(Usuario::getIdUsuario, Function.identity()));
        return historial.map(veto -> new Decision(veto,
                responsables.get(veto.getIdResponsable()).getNombreCompleto(),
                veto.getIdLevanto() == null ? null : responsables.get(veto.getIdLevanto()).getNombreCompleto()));
    }
}
