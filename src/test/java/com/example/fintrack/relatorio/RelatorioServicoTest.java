package com.example.fintrack.relatorio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.example.fintrack.PropriedadesDeTeste;
import com.example.fintrack.comum.ParametroInvalidoException;
import com.example.fintrack.lancamento.LancamentoRepository;
import com.example.fintrack.lancamento.TipoLancamento;
import com.example.fintrack.lancamento.TotalPorCategoria;
import com.example.fintrack.lancamento.TotalPorTipo;

@ExtendWith(MockitoExtension.class)
class RelatorioServicoTest {

    private static final UUID USUARIO = UUID.fromString("00000000-0000-0000-0000-0000000000d1");

    private record TotalTipo(TipoLancamento tipo, BigDecimal total) implements TotalPorTipo {

        @Override
        public TipoLancamento getTipo() {
            return tipo;
        }

        @Override
        public BigDecimal getTotal() {
            return total;
        }
    }

    private record TotalCategoria(UUID categoriaId, String categoria, String cor,
                                  TipoLancamento tipo, BigDecimal total)
            implements TotalPorCategoria {

        @Override
        public UUID getCategoriaId() {
            return categoriaId;
        }

        @Override
        public String getCategoria() {
            return categoria;
        }

        @Override
        public String getCor() {
            return cor;
        }

        @Override
        public TipoLancamento getTipo() {
            return tipo;
        }

        @Override
        public BigDecimal getTotal() {
            return total;
        }
    }

    @Mock
    private LancamentoRepository repositorio;

    private RelatorioServico servico;

    @BeforeEach
    void criarServico() {
        // relógio parado: a regra dos meses retroativos depende de "hoje"
        Clock hoje = Clock.fixed(Instant.parse("2026-12-13T12:00:00Z"), ZoneOffset.UTC);
        servico = new RelatorioServico(repositorio, PropriedadesDeTeste.padrao(), hoje);
    }

    @Test
    void deveMontarORelatorioComTotaisPorTipoEPorCategoria() {
        LocalDate inicio = LocalDate.of(2026, 10, 1);
        LocalDate fim = LocalDate.of(2026, 10, 31);
        when(repositorio.totaisPorTipo(USUARIO, inicio, fim)).thenReturn(List.of(
                new TotalTipo(TipoLancamento.RECEITA, new BigDecimal("5000.00")),
                new TotalTipo(TipoLancamento.DESPESA, new BigDecimal("1350.90"))));
        when(repositorio.totaisPorCategoria(USUARIO, inicio, fim)).thenReturn(List.of(
                new TotalCategoria(UUID.randomUUID(), "Salário", "#00AA55",
                        TipoLancamento.RECEITA, new BigDecimal("5000.00")),
                new TotalCategoria(UUID.randomUUID(), "Moradia", "#3366CC",
                        TipoLancamento.DESPESA, new BigDecimal("1200.00"))));

        RelatorioMensalResponse relatorio = servico.mensal(USUARIO, 2026, 10);

        assertThat(relatorio.ano()).isEqualTo(2026);
        assertThat(relatorio.mes()).isEqualTo(10);
        assertThat(relatorio.totalReceitas()).isEqualByComparingTo("5000.00");
        assertThat(relatorio.totalDespesas()).isEqualByComparingTo("1350.90");
        assertThat(relatorio.porCategoria()).hasSize(2);
        assertThat(relatorio.porCategoria().get(1).categoria()).isEqualTo("Moradia");
        assertThat(relatorio.porCategoria().get(1).total()).isEqualByComparingTo("1200.00");
    }

    @Test
    void deveDevolverZeroQuandoNaoHaLancamentosNoMes() {
        RelatorioMensalResponse relatorio = servico.mensal(USUARIO, 2026, 1);

        assertThat(relatorio.totalReceitas()).isEqualByComparingTo("0.00");
        assertThat(relatorio.totalDespesas()).isEqualByComparingTo("0.00");
        assertThat(relatorio.porCategoria()).isEmpty();
    }

    @Test
    void deveDevolverZeroNoTipoQueNaoTemMovimento() {
        LocalDate inicio = LocalDate.of(2026, 10, 1);
        LocalDate fim = LocalDate.of(2026, 10, 31);
        when(repositorio.totaisPorTipo(USUARIO, inicio, fim)).thenReturn(List.of(
                new TotalTipo(TipoLancamento.DESPESA, new BigDecimal("80.00"))));

        RelatorioMensalResponse relatorio = servico.mensal(USUARIO, 2026, 10);

        assertThat(relatorio.totalReceitas()).isEqualByComparingTo("0.00");
        assertThat(relatorio.totalDespesas()).isEqualByComparingTo("80.00");
    }

    @ParameterizedTest
    @CsvSource({ "2026,2,28", "2028,2,29", "2026,4,30", "2026,12,31" })
    void deveConsultarOPeriodoDoPrimeiroAoUltimoDiaDoMes(int ano, int mes, int ultimoDia) {
        servico.mensal(USUARIO, ano, mes);

        verify(repositorio).totaisPorTipo(USUARIO, LocalDate.of(ano, mes, 1), LocalDate.of(ano, mes, ultimoDia));
        verify(repositorio).totaisPorCategoria(USUARIO, LocalDate.of(ano, mes, 1), LocalDate.of(ano, mes, ultimoDia));
    }

    @ParameterizedTest
    @ValueSource(ints = { 0, 13, -1 })
    void deveRejeitarMesForaDe1a12SemConsultarOBanco(int mes) {
        assertThatThrownBy(() -> servico.mensal(USUARIO, 2026, mes))
                .isInstanceOf(ParametroInvalidoException.class);

        verifyNoInteractions(repositorio);
    }

    @ParameterizedTest
    @ValueSource(ints = { 1999, 2101 })
    void deveRejeitarAnoForaDaFaixaSemConsultarOBanco(int ano) {
        assertThatThrownBy(() -> servico.mensal(USUARIO, ano, 10))
                .isInstanceOf(ParametroInvalidoException.class);

        verifyNoInteractions(repositorio);
    }

    // hoje (relógio fixo) é 13/12/2026 e o limite é de 24 meses: o mais antigo aceito é 12/2024

    @Test
    void deveAceitarOMesNoLimiteDeMesesRetroativos() {
        servico.mensal(USUARIO, 2024, 12);

        verify(repositorio).totaisPorTipo(USUARIO, LocalDate.of(2024, 12, 1), LocalDate.of(2024, 12, 31));
    }

    @Test
    void deveRejeitarMesAlemDoLimiteDeMesesRetroativosSemConsultarOBanco() {
        assertThatThrownBy(() -> servico.mensal(USUARIO, 2024, 11))
                .isInstanceOf(ParametroInvalidoException.class)
                .hasMessageContaining("24 meses");

        verifyNoInteractions(repositorio);
    }
}