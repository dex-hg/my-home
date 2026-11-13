package pe.utp.myhome.cuenta;

import org.springframework.web.bind.annotation.BindParam;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** El contrato HTML conserva "password"; el dominio utiliza "contrasena". */
public record DatosRegistro(
        @NotBlank(message = "Escribe tu correo.")
        @Email(message = "Ingresa un correo válido.")
        @Size(max = 120, message = "El correo admite hasta 120 caracteres.") String correo,
        @BindParam("password") @NotBlank(message = "Escribe una contraseña.")
        @Size(min = 8, message = "La contraseña debe tener al menos 8 caracteres.") String contrasena,
        @NotBlank(message = "Escribe tu DNI.")
        @Pattern(regexp = "[0-9]{8}", message = "El DNI debe tener ocho dígitos.") String dni,
        @NotBlank(message = "Selecciona un rol.")
        @Pattern(regexp = "INQUILINO|PROPIETARIO", message = "Selecciona inquilino o propietario.") String rol) {
    public DatosRegistro {
        correo = correo == null ? null : correo.strip();
    }
    @Override public String toString() { return "DatosRegistro[contenido protegido]"; }
}
