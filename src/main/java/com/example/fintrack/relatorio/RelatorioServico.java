package com.example.fintrack.relatorio;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.fintrack.comum.ParametroInvalidoException;
import com.example.fintrack.config.FintrackPropriedades;
import com.example.fintrack.lancamento.LancamentoRepository;
import com.example.fintrack.lancamento.TipoLancamento;
import com.example.fintrack.lancamento.TotalPorTipo;

@Service
@Transactional(readOnly = true)
public class RelatorioServico {

    private static final BigDecimal ZERO = new BigDecimal("0.00");

    private final LancamentoRepository repositorio;
    private final int mesesRetroativosMaximos;
    private final Clock relogio;

    public RelatorioServico(LancamentoRepository repositorio, FintrackPropriedades propriedades, Clock relogio) {
        this.repositorio = repositorio;
        this.mesesRetroativosMaximos = propriedades.relatorio().mesesRetroativosMaximos();
        this.relogio = relogio;
    }

    public RelatorioMensalResponse mensal(UUID usuarioId, int ano, int mes) {
        if (mes < 1 || mes > 12) {
            throw new ParametroInvalidoException("O mês deve estar entre 1 e 12");
        }
        if (ano < 2000 || ano > 2100) {
            throw new ParametroInvalidoException("O ano deve estar entre 2000 e 2100");
        }

        YearMonth periodo = YearMonth.of(ano, mes);
        YearMonth maisAntigoPermitido = YearMonth.now(relogio).minusMonths(mesesRetroativosMaximos);
        if (periodo.isBefore(maisAntigoPermitido)) {
            throw new ParametroInvalidoException("O relatório aceita no máximo " + mesesRetroativosMaximos
                    + " meses para trás (a partir de " + maisAntigoPermitido + ")");
        }

        LocalDate inicio = periodo.atDay(1);
        LocalDate fim = periodo.atEndOfMonth();

        Map<TipoLancamento, BigDecimal> totais = repositorio.totaisPorTipo(usuarioId, inicio, fim).stream()
                .collect(Collectors.toMap(TotalPorTipo::getTipo, TotalPorTipo::getTotal));

        return new RelatorioMensalResponse(
                ano,
                mes,
                totais.getOrDefault(TipoLancamento.RECEITA, ZERO),
                totais.getOrDefault(TipoLancamento.DESPESA, ZERO),
                repositorio.totaisPorCategoria(usuarioId, inicio, fim).stream()
                        .map(TotalCategoriaResponse::de)
                        .toList());
    }
}