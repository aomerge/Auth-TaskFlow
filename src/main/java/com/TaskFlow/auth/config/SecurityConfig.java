package com.TaskFlow.auth.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class SecurityConfig {
    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .authorizeHttpRequests(authz -> authz
                        // Solo permitir requests que vengan del Gateway
                        .requestMatchers("/actuator/**").permitAll()
                        .anyRequest().authenticated()
                )
                // NO validar JWT aquí - confiar en headers del Gateway
                .addFilterBefore(new GatewayHeaderFilter(), UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}
