package com.example.fintrack.relatorio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.example.fintrack.lancamento.TipoLancamento;

/**
 * Converte o relatório mensal em CSV no padrão RFC 4180: vírgula separa as colunas, ponto
 * separa as casas decimais e cada linha termina com CRLF. Exemplo:
 *
 * <pre>
 * ano,mes,tipo,categoria,total
 * 2026,10,RECEITA,Salário,5000.00
 * 2026,10,DESPESA,Moradia,1200.00
 * 2026,10,RECEITA,,5000.00      (categoria vazia = total do tipo no mês)
 * 2026,10,DESPESA,,1350.90
 * </pre>
 */
final class RelatorioCsv {

    static final String CABECALHO = "ano,mes,tipo,categoria,total";
    private static final String FIM_DE_LINHA = "\r\n";

    private RelatorioCsv() {
    }

    static String gerar(RelatorioMensalResponse relatorio) {
        Stream<String> porCategoria = relatorio.porCategoria().stream()
                .map(t -> linha(relatorio, t.tipo(), t.categoria(), t.total()));
        Stream<String> totais = Stream.of(
                linha(relatorio, TipoLancamento.RECEITA, "", relatorio.totalReceitas()),
                linha(relatorio, TipoLancamento.DESPESA, "", relatorio.totalDespesas()));

        return Stream.of(Stream.of(CABECALHO), porCategoria, totais)
                .flatMap(s -> s)
                .collect(Collectors.joining(FIM_DE_LINHA, "", FIM_DE_LINHA));
    }

    private static String linha(RelatorioMensalResponse r, TipoLancamento tipo, String categoria, BigDecimal total) {
        return String.join(",",
                String.valueOf(r.ano()),
                String.valueOf(r.mes()),
                tipo.name(),
                texto(categoria),
                total.setScale(2, RoundingMode.HALF_EVEN).toPlainString());
    }

    /**
     * Prepara um texto digitado pelo usuário (o nome da categoria) para ir numa célula:
     * <ul>
     *   <li>começando com = + - @ (ou tab, CR), o Excel o executaria como fórmula
     *       ("injeção de CSV"); um apóstrofo na frente faz a planilha tratá-lo como texto;</li>
     *   <li>com vírgula, aspas ou quebra de linha, vai entre aspas, e as aspas internas são
     *       dobradas (regra do RFC 4180).</li>
     * </ul>
     */
    static String texto(String valor) {
        String seguro = !valor.isEmpty() && "=+-@\t\r".indexOf(valor.charAt(0)) >= 0 ? "'" + valor : valor;
        if (seguro.contains(",") || seguro.contains("\"") || seguro.contains("\n") || seguro.contains("\r")) {
            return "\"" + seguro.replace("\"", "\"\"") + "\"";
        }
        return seguro;
    }
}
