package com.example.fintrack.observabilidade;

import org.springframework.boot.health.contributor.AbstractHealthIndicator;
import org.springframework.boot.health.contributor.Health;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Aparece em /actuator/health como o componente "banco" (nome do bean sem o sufixo
 * HealthIndicator). Vai além do "db" do Spring Boot, que só testa a conexão: confere que
 * o schema foi criado pelo Flyway e informa a versão da última migration aplicada.
 *
 * Se a consulta lançar exceção, o AbstractHealthIndicator responde DOWN sozinho, e o
 * status geral da aplicação vira DOWN (HTTP 503).
 */
@Component
public class BancoHealthIndicator extends AbstractHealthIndicator {

    static final String CONSULTA_VERSAO = """
            select version from flyway_schema_history
            where success and version is not null
            order by installed_rank desc
            limit 1
            """;

    private final JdbcTemplate jdbc;

    public BancoHealthIndicator(JdbcTemplate jdbc) {
        super("Banco de dados indisponível");
        this.jdbc = jdbc;
    }

    @Override
    protected void doHealthCheck(Health.Builder status) {
        String versao = jdbc.queryForObject(CONSULTA_VERSAO, String.class);
        status.up().withDetail("versaoDoSchema", versao);
    }
}
