package pe.utp.myhome.cuenta;

import org.springframework.stereotype.Component;
import pe.utp.myhome.correo.CorreoTransaccional;
import pe.utp.myhome.cuenta.ServicioVerificacionesCorreo.Emision;

@Component
class EntregaCodigoCorreo {
    static final String ERROR_ENVIO = "No pudimos confirmar el envío. Espera un minuto para solicitar otro código. Si el mensaje llega, puedes usarlo mientras siga vigente.";
    private final CorreoTransaccional correo;

    EntregaCodigoCorreo(CorreoTransaccional correo) { this.correo = correo; }

    boolean entregar(Emision emision) {
        String texto = "Tu código para «" + emision.asunto() + "» en My Home es " + emision.codigo()
                + ".\n\nÚsalo en la pantalla que lo solicitó. Caduca en un máximo de 10 minutos. Si no lo solicitaste, ignora este mensaje.";
        return correo.enviar(emision.destino(), emision.asunto() + " | My Home", texto, emision.envio())
                == CorreoTransaccional.Resultado.ENVIADO;
    }
}
