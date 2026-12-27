package com.novelrealm.platform.security;

import java.nio.charset.StandardCharsets;
import java.util.List;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import com.nimbusds.jose.jwk.source.ImmutableSecret;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

/**
 * Signs and checks the tokens with Nimbus and a shared HMAC secret. Nimbus comes with the JOSE module of Spring
 * Security, where the other JWT libraries would bring Jackson 2 beside the Jackson 3 of Spring Boot 4.
 */
@Configuration
@EnableConfigurationProperties(JwtProperties.class)
class JwtConfig {

    private static final String HMAC_SHA256 = "HmacSHA256";

    private final SecretKey key;

    JwtConfig(JwtProperties properties) {
        this.key = new SecretKeySpec(properties.secret().getBytes(StandardCharsets.UTF_8), HMAC_SHA256);
    }

    @Bean
    JwtEncoder jwtEncoder() {
        return new NimbusJwtEncoder(new ImmutableSecret<>(key));
    }

    /**
     * Checks the signature and the expiry of every token it decodes, then that its account still accepts it. The port
     * is resolved at the first token: the filter that decodes them is created with the web server, before the
     * repositories behind the port may be, and in the tests before the database of the context is known.
     */
    @Bean
    JwtDecoder jwtDecoder(@Lazy SessionValidityPort sessions) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithValidators(List.of(new SessionJwtValidator(sessions))));

        return decoder;
    }
}
