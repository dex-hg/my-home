package pe.utp.myhome.cuenta;

import java.util.List;
import org.springframework.stereotype.Component;
import pe.utp.myhome.correo.CorreoTransaccional;
import pe.utp.myhome.correo.PlantillasCorreo;
import pe.utp.myhome.cuenta.ServicioVerificacionesCorreo.Emision;

@Component
class EntregaCodigoCorreo {
    static final String ERROR_ENVIO = "No pudimos confirmar el envío. Espera un minuto para solicitar otro código. Si el mensaje llega, puedes usarlo mientras siga vigente.";
    private final CorreoTransaccional correo;
    private final PlantillasCorreo plantillas;

    EntregaCodigoCorreo(CorreoTransaccional correo, PlantillasCorreo plantillas) {
        this.correo = correo;
        this.plantillas = plantillas;
    }

    boolean entregar(Emision emision) {
        String asunto = switch (emision.finalidad()) {
            case INGRESO -> "Código de inicio de sesión de My Home";
            case VERIFICAR_CORREO -> "Confirma tu correo en My Home";
            default -> emision.finalidad().asunto() + " en My Home";
        };
        var contenido = plantillas.crear(asunto, List.of(
                "Ingresa el código que aparece abajo en la pantalla de My Home donde lo solicitaste.",
                "El código vence el " + PlantillasCorreo.fechaLima(emision.caducaEn()) + ". Mantenlo en privado.",
                "Si no solicitaste este código, puedes ignorar el mensaje."), emision.codigo(), null);
        return correo.enviar(correo.preparar(emision.destino(), contenido, emision.envio()))
                == CorreoTransaccional.Resultado.ENVIADO;
    }
}
