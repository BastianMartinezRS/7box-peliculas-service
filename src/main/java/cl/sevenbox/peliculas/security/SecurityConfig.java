package cl.sevenbox.peliculas.security;

import cl.sevenbox.peliculas.security.CommonSecuritySupport;
import cl.sevenbox.peliculas.security.JwtService;
import cl.sevenbox.peliculas.security.StatelessJwtAuthFilter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final JwtService jwtService;
    private final String allowedOriginsRaw;
    private final String internalSecret;

    public SecurityConfig(
            JwtService jwtService,
            @Value("${app.cors.allowed-origins:*}") String allowedOriginsRaw,
            @Value("${app.internal.secret:7box-internal-secret}") String internalSecret) {
        this.jwtService = jwtService;
        this.allowedOriginsRaw = allowedOriginsRaw;
        this.internalSecret = internalSecret;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        CommonSecuritySupport.applyCommonHttpDefaults(
                        http,
                        CommonSecuritySupport.buildCorsConfigurationSource(allowedOriginsRaw)
                )
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers(request -> request.getRequestURI().startsWith("/internal/")
                                && internalSecret.equals(request.getHeader("X-Internal-Secret"))).permitAll()
                        .requestMatchers("/internal/**").denyAll()
                        .requestMatchers(
                                "/actuator/health",
                                "/swagger-ui.html",
                                "/swagger-ui/**",
                                "/v3/api-docs/**",
                                "/h2-console/**"
                        ).permitAll()
                        .requestMatchers("/api/**").authenticated()
                        .anyRequest().permitAll()
                )
                .addFilterBefore(new StatelessJwtAuthFilter(jwtService), UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}
