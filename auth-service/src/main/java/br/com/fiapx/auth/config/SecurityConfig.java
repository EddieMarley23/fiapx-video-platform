package br.com.fiapx.auth.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.SecurityFilterChain;

/** O auth-service só expõe as rotas públicas de cadastro e login; todo o resto é negado. */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

	@Bean
	public SecurityFilterChain securityFilterChain(HttpSecurity http) {
		return http
			.csrf(AbstractHttpConfigurer::disable)
			.httpBasic(AbstractHttpConfigurer::disable)
			.formLogin(AbstractHttpConfigurer::disable)
			.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
			.authorizeHttpRequests(auth ->
				auth
					.requestMatchers(HttpMethod.POST, "/api/auth/register", "/api/auth/login")
					.permitAll()
					.requestMatchers("/actuator/health/**", "/actuator/health", "/actuator/info", "/actuator/prometheus")
					.permitAll()
					.requestMatchers("/api/auth/v3/api-docs/**", "/api/auth/swagger-ui.html", "/api/auth/swagger-ui/**")
					.permitAll()
					.requestMatchers("/error")
					.permitAll()
					.anyRequest()
					.denyAll()
			)
			.build();
	}

	/** Evita que o Spring Boot crie o usuário em memória padrão com senha gerada. */
	@Bean
	public UserDetailsService userDetailsService() {
		return username -> {
			throw new UsernameNotFoundException(username);
		};
	}
}
