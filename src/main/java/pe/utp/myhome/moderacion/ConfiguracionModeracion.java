package pe.utp.myhome.moderacion;

import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

@Configuration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
class ConfiguracionModeracion {
    @Bean(defaultCandidate = false)
    ThreadPoolTaskScheduler programadorModeracion() {
        var programador = new ThreadPoolTaskScheduler();
        programador.setPoolSize(2);
        programador.setThreadNamePrefix("moderacion-");
        return programador;
    }
}
