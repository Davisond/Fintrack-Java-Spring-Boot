package com.example.fintrack.lancamento;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Pageable;

import com.example.fintrack.TestcontainersConfig;
import com.example.fintrack.categoria.Categoria;
import com.example.fintrack.categoria.CategoriaRepository;
import com.example.fintrack.conta.Conta;
import com.example.fintrack.conta.ContaRepository;

import jakarta.persistence.EntityManager;

@DataJpaTest
@Import(TestcontainersConfig.class)
class LancamentoRepositoryTest {

    private static final LocalDate INICIO_OUTUBRO = LocalDate.of(2026, 10, 1);
    private static final LocalDate FIM_OUTUBRO = LocalDate.of(2026, 10, 31);

    @Autowired
    private LancamentoRepository lancamentos;

    @Autowired
    private ContaRepository contas;

    @Autowired
    private CategoriaRepository categorias;

    @Autowired
    private EntityManager entityManager;

    private Conta corrente;
    private Conta cartao;
    private Categoria mercado;
    private Categoria salario;

    @BeforeEach
    void prepararDados() {
        corrente = contas.save(new Conta("Conta corrente", new BigDecimal("1000.00")));
        cartao = contas.save(new Conta("Cartão Nubank", BigDecimal.ZERO));
        mercado = categorias.save(new Categoria("Mercado", "#FF8800"));
        salario = categorias.save(new Categoria("Salário", "#00AA55"));

        lancar("Salário", "5000.00", LocalDate.of(2026, 10, 5), TipoLancamento.RECEITA, corrente, salario);
        lancar("Feira", "150.90", LocalDate.of(2026, 10, 1), TipoLancamento.DESPESA, corrente, mercado);
        lancar("Supermercado", "89.10", LocalDate.of(2026, 10, 31), TipoLancamento.DESPESA, cartao, mercado);
        lancar("Padaria", "200.00", LocalDate.of(2026, 11, 1), TipoLancamento.DESPESA, corrente, mercado);
    }

    @Test
    void semFiltrosDeveRetornarTodosOsLancamentos() {
        assertThat(pesquisar(new FiltroLancamento(null, null, null, null, null)))
                .containsExactlyInAnyOrder("Salário", "Feira", "Supermercado", "Padaria");
    }

    @Test
    void deveFiltrarPorConta() {
        assertThat(pesquisar(new FiltroLancamento(cartao.getId(), null, null, null, null)))
                .containsExactly("Supermercado");
    }

    @Test
    void deveFiltrarPorCategoria() {
        assertThat(pesquisar(new FiltroLancamento(null, salario.getId(), null, null, null)))
                .containsExactly("Salário");
    }

    @Test
    void deveFiltrarPorTipo() {
        assertThat(pesquisar(new FiltroLancamento(null, null, TipoLancamento.DESPESA, null, null)))
                .containsExactlyInAnyOrder("Feira", "Supermercado", "Padaria");
    }

    @Test
    void deveIncluirOPrimeiroEOUltimoDiaDoPeriodo() {
        var outubro = new FiltroLancamento(null, null, null,
                LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31));

        assertThat(pesquisar(outubro))
                .containsExactlyInAnyOrder("Feira", "Salário", "Supermercado");
    }

    @Test
    void deveCombinarTodosOsFiltros() {
        var filtro = new FiltroLancamento(corrente.getId(), mercado.getId(), TipoLancamento.DESPESA,
                LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31));

        assertThat(pesquisar(filtro)).containsExactly("Feira");
    }

    @Test
    void deveSomarReceitasEDespesasDoMes() {
        Map<TipoLancamento, BigDecimal> totais = lancamentos.totaisPorTipo(INICIO_OUTUBRO, FIM_OUTUBRO)
                .stream()
                .collect(Collectors.toMap(TotalPorTipo::getTipo, TotalPorTipo::getTotal));

        assertThat(totais).hasSize(2);
        assertThat(totais.get(TipoLancamento.RECEITA)).isEqualByComparingTo("5000.00");
        assertThat(totais.get(TipoLancamento.DESPESA)).isEqualByComparingTo("240.00");
    }

    @Test
    void deveAgruparPorCategoriaOrdenandoDoMaiorParaOMenorTotal() {
        List<TotalPorCategoria> totais = lancamentos.totaisPorCategoria(INICIO_OUTUBRO, FIM_OUTUBRO);

        assertThat(totais).extracting(TotalPorCategoria::getCategoria)
                .containsExactly("Salário", "Mercado");
        assertThat(totais.get(1).getTipo()).isEqualTo(TipoLancamento.DESPESA);
        assertThat(totais.get(1).getTotal()).isEqualByComparingTo("240.00");
    }

    @Test
    void mesSemLancamentosNaoDeveTerTotais() {
        assertThat(lancamentos.totaisPorTipo(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31)))
                .isEmpty();
    }

    @Test
    void deveExistirIndicePorContaEDataNaTabelaDeLancamento() {
        List<?> definicoes = entityManager.createNativeQuery("""
                select indexdef from pg_indexes
                 where tablename = 'lancamento'
                   and indexname = 'idx_lancamento_conta_data'
                """).getResultList();

        assertThat(definicoes).singleElement().asString()
                .contains("(conta_id, data)");
    }

    private void lancar(String descricao, String valor, LocalDate data, TipoLancamento tipo,
                        Conta conta, Categoria categoria) {
        lancamentos.save(new Lancamento(descricao, new BigDecimal(valor), data, tipo, conta, categoria));
    }

    private List<String> pesquisar(FiltroLancamento filtro) {
        return lancamentos.findAll(LancamentoSpecs.comFiltro(filtro), Pageable.unpaged())
                .map(Lancamento::getDescricao)
                .getContent();
    }
}
