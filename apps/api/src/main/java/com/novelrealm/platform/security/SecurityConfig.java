package com.novelrealm.platform.security;

import jakarta.servlet.DispatcherType;

import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.servlet.LocaleResolver;

import tools.jackson.databind.json.JsonMapper;

@Configuration
public class SecurityConfig {

    // Exists only where springdoc.api-docs.enabled is true: the dev profile and the tests.
    private static final String API_DESCRIPTION = "/v3/api-docs/**";

    private final JwtAuthenticationFilter jwtAuthenticationFilter;

    SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
    }

    /**
     * The token alone authenticates a request, and the API keeps no session. A request without a valid one gets the 401
     * of {@link ApiEntryPointAdapter}.
     *
     * <p>The async and error dispatches of a request pass: the request dispatch that started them was authorized
     * already, {@link JwtAuthenticationFilter}, which runs once per request, does not authenticate them again, and a
     * refusal could not be written on the response of an event stream, which is already streaming.
     */
    @Bean
    SecurityFilterChain filterChain(HttpSecurity http, MessageSource messages, LocaleResolver locales, JsonMapper json)
            throws Exception {
        http
                .cors(cors -> {
                })
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(authorize -> authorize
                        .dispatcherTypeMatchers(DispatcherType.ASYNC, DispatcherType.ERROR).permitAll()
                        .requestMatchers("/api/auth/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/releases/latest").permitAll()
                        .requestMatchers("/uploads/**").permitAll()
                        .requestMatchers(API_DESCRIPTION).permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(new ApiEntryPointAdapter(messages, locales, json)))
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}
