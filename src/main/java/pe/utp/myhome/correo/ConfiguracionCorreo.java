package pe.utp.myhome.correo;

import java.time.Clock;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
class ConfiguracionCorreo {
    @Bean
    @Qualifier("relojCorreo")
    Clock relojCorreo() { return Clock.systemUTC(); }
}
