package pe.utp.myhome.seguridad;

import jakarta.servlet.DispatcherType;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.savedrequest.NullRequestCache;

@Configuration
public class ConfiguracionSeguridad {
    @Bean
    public PasswordEncoder codificadorContrasenas() { return new BCryptPasswordEncoder(12); }

    @Bean
    public AuthenticationManager autenticador(ServicioIdentidad identidades, PasswordEncoder codificador) {
        DaoAuthenticationProvider proveedor = new DaoAuthenticationProvider(identidades);
        proveedor.setPasswordEncoder(codificador);
        return new ProviderManager(proveedor);
    }

    @Bean
    public SecurityContextRepository repositorioContexto() { return new HttpSessionSecurityContextRepository(); }

    @Bean
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    public SecurityFilterChain filtros(HttpSecurity http, ProteccionOrigen origen,
                                      SecurityContextRepository contexto, ServicioSesion sesiones) throws Exception {
        var cargas = new ProteccionCargas(sesiones);
        var rutas = PathPatternRequestMatcher.withDefaults();
        var recuperacion = rutas.matcher("/recuperar-contrasena/**");
        var formularioRecuperacion = rutas.matcher(HttpMethod.POST, "/recuperar-contrasena/**");
        var formularioFavoritos = rutas.matcher(HttpMethod.POST, "/favoritos/cambiar");
        var formulariosBusquedas = rutas.matcher(HttpMethod.POST, "/busquedas/**");
        var finalizarAlquiler = rutas.matcher(HttpMethod.POST, "/alquileres/finalizar");
        var fechasAlquiler = rutas.matcher(HttpMethod.POST, "/alquileres/fechas");
        var cargaContrato = rutas.matcher(HttpMethod.POST, ProteccionCargas.RUTA_CONTRATO);
        return http
                .securityContext(configuracion -> configuracion.securityContextRepository(contexto))
                .csrf(configuracion -> configuracion.requireCsrfProtectionMatcher(solicitud ->
                                formularioRecuperacion.matches(solicitud) || formularioFavoritos.matches(solicitud)
                                        || formulariosBusquedas.matches(solicitud) || finalizarAlquiler.matches(solicitud)
                                        || fechasAlquiler.matches(solicitud) || cargaContrato.matches(solicitud)
                                        || origen.requiereToken(solicitud))
                        .csrfTokenRequestHandler(cargas))
                .headers(configuracion -> configuracion.addHeaderWriter((solicitud, respuesta) -> {
                    if (recuperacion.matches(solicitud)) {
                        respuesta.setHeader("Referrer-Policy", "no-referrer");
                        respuesta.setHeader("Cache-Control", "no-store");
                        respuesta.setHeader("X-Robots-Tag", "noindex, nofollow");
                    }
                }))
                .authorizeHttpRequests(permisos -> permisos
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.GET, "/", "/sesion/csrf", "/css/**", "/js/**",
                                "/images/**", "/webjars/**", "/datos/limite-sjl.geojson", "/favicon.ico", "/activar-acceso",
                                "/login/codigo", "/notificaciones/enlace").permitAll()
                        .requestMatchers(HttpMethod.POST, "/registro", "/login", "/activar-acceso", "/login/codigo", "/login/codigo/reenviar").permitAll()
                        .requestMatchers(HttpMethod.GET, "/recuperar-contrasena/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/recuperar-contrasena", "/recuperar-contrasena/enlace",
                                "/recuperar-contrasena/nueva").permitAll()
                        .requestMatchers(formularioFavoritos).permitAll()
                        .requestMatchers(formulariosBusquedas).authenticated()
                        .requestMatchers("/admin/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/inmuebles/*/fotos/*").permitAll()
                        .requestMatchers(HttpMethod.HEAD, "/inmuebles/*/fotos/*").permitAll()
                        .requestMatchers(HttpMethod.GET, "/inmuebles/*/sustentos/*").hasAnyRole("ADMIN", "PROPIETARIO")
                        .requestMatchers(HttpMethod.HEAD, "/inmuebles/*/sustentos/*").hasAnyRole("ADMIN", "PROPIETARIO")
                        .requestMatchers(HttpMethod.POST, "/publicar", "/inmuebles/reenviar", "/inmuebles/ubicacion",
                                "/inmuebles/archivos", "/inmuebles/datos-ficha", "/inmuebles/vigencia").hasRole("PROPIETARIO")
                        .requestMatchers(HttpMethod.GET, "/ubicaciones/buscar").hasRole("PROPIETARIO")
                        .requestMatchers(HttpMethod.POST, "/visitas/disponibilidad/semana", "/visitas/disponibilidad/excepcion").hasRole("PROPIETARIO")
                        .requestMatchers(HttpMethod.POST, "/alquileres/proponer", "/alquileres/retirar").hasRole("PROPIETARIO")
                        .requestMatchers(HttpMethod.POST, "/alquileres/aceptar", "/alquileres/rechazar").authenticated()
                        .requestMatchers(finalizarAlquiler, fechasAlquiler).hasRole("PROPIETARIO")
                        .requestMatchers(cargaContrato).authenticated()
                        .requestMatchers(HttpMethod.GET, "/alquileres/contrato").authenticated()
                        .requestMatchers(HttpMethod.HEAD, "/alquileres/contrato").authenticated()
                        .requestMatchers("/mensajes/**").hasAnyRole("INQUILINO", "PROPIETARIO")
                        .requestMatchers(HttpMethod.POST, "/notificaciones/abrir", "/notificaciones/leer", "/notificaciones/leer-todas").authenticated()
                        .requestMatchers(HttpMethod.POST, "/visitas/agendar", "/visitas/cancelar", "/resenas/publicar").authenticated()
                        .requestMatchers("/logout", "/cuenta/contrasena", "/cuenta/contacto", "/cuenta/seguridad/codigo",
                                "/cuenta/seguridad/codigo/iniciar", "/cuenta/seguridad/codigo/reenviar", "/cuenta/avisos-correo").authenticated()
                        .anyRequest().denyAll())
                .addFilterBefore(new FiltroSesionVigente(sesiones), AuthorizationFilter.class)
                .addFilterAfter(cargas, AuthorizationFilter.class)
                .exceptionHandling(configuracion -> configuracion
                        .authenticationEntryPoint((solicitud, respuesta, excepcion) ->
                                respuesta.sendRedirect(solicitud.getContextPath() + "/?vista=login")))
                .requestCache(configuracion -> configuracion.requestCache(new NullRequestCache()))
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .build();
    }
}
