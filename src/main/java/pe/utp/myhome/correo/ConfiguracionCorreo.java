package pe.utp.myhome.correo;

import java.time.Clock;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

@Configuration
@EnableScheduling
class ConfiguracionCorreo {
    @Bean
    @Qualifier("relojCorreo")
    Clock relojCorreo() { return Clock.systemUTC(); }

    @Bean(defaultCandidate = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    ThreadPoolTaskScheduler programadorRecuperacion() {
        var programador = new ThreadPoolTaskScheduler();
        programador.setThreadNamePrefix("recuperacion-");
        return programador;
    }
}
