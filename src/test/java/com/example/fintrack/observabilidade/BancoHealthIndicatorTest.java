package com.example.fintrack.observabilidade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.Status;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;

@ExtendWith(MockitoExtension.class)
class BancoHealthIndicatorTest {

    @Mock
    private JdbcTemplate jdbc;

    @InjectMocks
    private BancoHealthIndicator indicador;

    @Test
    void deveFicarUpEInformarAVersaoDoSchemaQuandoOBancoResponde() {
        when(jdbc.queryForObject(BancoHealthIndicator.CONSULTA_VERSAO, String.class)).thenReturn("7");

        Health saude = indicador.health();

        assertThat(saude.getStatus()).isEqualTo(Status.UP);
        assertThat(saude.getDetails()).containsEntry("versaoDoSchema", "7");
    }

    @Test
    void deveFicarDownQuandoOBancoNaoResponde() {
        when(jdbc.queryForObject(BancoHealthIndicator.CONSULTA_VERSAO, String.class))
                .thenThrow(new DataAccessResourceFailureException("conexão recusada"));

        Health saude = indicador.health();

        assertThat(saude.getStatus()).isEqualTo(Status.DOWN);
    }
}
