package com.example.fintrack.relatorio;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.example.fintrack.lancamento.TipoLancamento;

class RelatorioCsvTest {

    @Test
    void deveGerarCabecalhoUmaLinhaPorCategoriaEOsTotaisComCrlf() {
        RelatorioMensalResponse relatorio = new RelatorioMensalResponse(2026, 10,
                new BigDecimal("5000.00"), new BigDecimal("1350.9"),
                List.of(categoria("Salário", TipoLancamento.RECEITA, "5000.00"),
                        categoria("Moradia", TipoLancamento.DESPESA, "1200")));

        assertThat(RelatorioCsv.gerar(relatorio)).isEqualTo(
                "ano,mes,tipo,categoria,total\r\n"
                        + "2026,10,RECEITA,Salário,5000.00\r\n"
                        + "2026,10,DESPESA,Moradia,1200.00\r\n"
                        + "2026,10,RECEITA,,5000.00\r\n"
                        + "2026,10,DESPESA,,1350.90\r\n");
    }

    @Test
    void mesSemLancamentosDeveTerSoCabecalhoETotaisZerados() {
        RelatorioMensalResponse vazio = new RelatorioMensalResponse(2026, 1,
                new BigDecimal("0.00"), new BigDecimal("0.00"), List.of());

        assertThat(RelatorioCsv.gerar(vazio)).isEqualTo(
                "ano,mes,tipo,categoria,total\r\n"
                        + "2026,1,RECEITA,,0.00\r\n"
                        + "2026,1,DESPESA,,0.00\r\n");
    }

    @ParameterizedTest(name = "[{0}] vira [{1}]")
    @CsvSource(delimiter = '|', quoteCharacter = '`', value = {
            "Mercado               | Mercado",
            "Casa, água e luz      | `\"Casa, água e luz\"`",
            "Bar do \"Zé\"         | `\"Bar do \"\"Zé\"\"\"`",
            // começa com caractere de fórmula: o apóstrofo impede o Excel de executar
            "=HYPERLINK(\"x\")     | `\"'=HYPERLINK(\"\"x\"\")\"`",
            "+5511999990000        | '+5511999990000",
            "-10                   | '-10",
            "@SOMA(A1)             | '@SOMA(A1)"
    })
    void deveProtegerTextoDigitadoPeloUsuario(String nome, String esperado) {
        assertThat(RelatorioCsv.texto(nome)).isEqualTo(esperado);
    }

    private static TotalCategoriaResponse categoria(String nome, TipoLancamento tipo, String total) {
        return new TotalCategoriaResponse(UUID.randomUUID(), nome, "#000000", tipo, new BigDecimal(total));
    }
}
