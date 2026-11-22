package pe.utp.myhome;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.core.env.StandardEnvironment;
import pe.utp.myhome.compartido.ConfiguracionSupabase;

@SpringBootApplication
public class MyHomeApplication {
    public static void main(String[] argumentos) {
        if (argumentos.length > 0 && "migrar-supabase".equals(argumentos[0])) {
            if (argumentos.length != 1) {
                throw new IllegalArgumentException("Configura migrar-supabase mediante variables de entorno.");
            }
            ConfiguracionSupabase.migrar(new StandardEnvironment());
            return;
        }
        SpringApplication.run(MyHomeApplication.class, argumentos);
    }
}
