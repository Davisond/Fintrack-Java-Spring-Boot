package com.example.fintrack.config;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuração do JWT, lida de {@code fintrack.jwt.*} no application.yml.
 *
 * @param segredo  chave do HS256, vinda da variável de ambiente JWT_SECRET
 * @param validade tempo de vida do token (ex.: 1h)
 */
@ConfigurationProperties("fintrack.jwt")
public record JwtPropriedades(String segredo, Duration validade) {

    /** HS256 usa chave de 256 bits = 32 bytes. */
    static final int TAMANHO_MINIMO_EM_BYTES = 32;

    public JwtPropriedades {
        if (segredo == null || segredo.getBytes(StandardCharsets.UTF_8).length < TAMANHO_MINIMO_EM_BYTES) {
            throw new IllegalStateException(
                    "JWT_SECRET precisa ter no mínimo " + TAMANHO_MINIMO_EM_BYTES + " bytes");
        }
        if (validade == null || validade.isNegative() || validade.isZero()) {
            throw new IllegalStateException("fintrack.jwt.validade precisa ser positiva");
        }
    }
}
