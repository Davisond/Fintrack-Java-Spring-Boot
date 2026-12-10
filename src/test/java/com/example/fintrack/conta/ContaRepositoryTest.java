package com.example.fintrack.conta;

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
import org.springframework.data.domain.Sort;

import com.example.fintrack.TestcontainersConfig;
import com.example.fintrack.usuario.Usuario;
import com.example.fintrack.usuario.UsuarioRepository;
import com.example.fintrack.categoria.Categoria;
import com.example.fintrack.categoria.CategoriaRepository;
import com.example.fintrack.lancamento.Lancamento;
import com.example.fintrack.lancamento.LancamentoRepository;
import com.example.fintrack.lancamento.TipoLancamento;

@DataJpaTest
@Import(TestcontainersConfig.class)
class ContaRepositoryTest {

    @Autowired
    private ContaRepository contas;

    @Autowired
    private UsuarioRepository usuarios;

    private Usuario dono;
    private Usuario outro;
    private Conta contaDoOutro;

    @Autowired
    private CategoriaRepository categorias;

    @Autowired
    private LancamentoRepository lancamentos;

    private Conta corrente;
    private Conta cartao;
    private Conta poupanca;

    @BeforeEach
    void prepararDados() {
        dono = usuarios.save(new Usuario("dono@teste.com", "hash-qualquer"));
        corrente = contas.save(new Conta("Conta corrente", new BigDecimal("1000.00"), dono));
        cartao = contas.save(new Conta("Cartão Nubank", BigDecimal.ZERO, dono));
        poupanca = contas.save(new Conta("Poupança", new BigDecimal("300.00"), dono));
        Categoria geral = categorias.save(new Categoria("Geral", "#999999"));

        lancar("Salário", "5000.00", TipoLancamento.RECEITA, corrente, geral);
        lancar("Feira", "150.90", TipoLancamento.DESPESA, corrente, geral);
        lancar("Padaria", "200.00", TipoLancamento.DESPESA, corrente, geral);
        lancar("Supermercado", "89.10", TipoLancamento.DESPESA, cartao, geral);

        // outro usuário com conta e lançamento: nunca pode aparecer nas consultas do dono
        outro = usuarios.save(new Usuario("outro@teste.com", "hash-qualquer"));
        contaDoOutro = contas.save(new Conta("Conta do outro", new BigDecimal("50.00"), outro));
        lancar("Aluguel do outro", "999.99", TipoLancamento.DESPESA, contaDoOutro, geral);
    }

    @Test
    void deveSomarReceitasEDespesasDaConta() {
        Map<TipoLancamento, BigDecimal> totais = porTipo(contas.movimentosDaConta(corrente.getId()));

        assertThat(totais).hasSize(2);
        assertThat(totais.get(TipoLancamento.RECEITA)).isEqualByComparingTo("5000.00");
        assertThat(totais.get(TipoLancamento.DESPESA)).isEqualByComparingTo("350.90");
    }

    @Test
    void naoDeveMisturarLancamentosDeOutrasContas() {
        Map<TipoLancamento, BigDecimal> totais = porTipo(contas.movimentosDaConta(cartao.getId()));

        assertThat(totais).containsOnlyKeys(TipoLancamento.DESPESA);
        assertThat(totais.get(TipoLancamento.DESPESA)).isEqualByComparingTo("89.10");
    }

    @Test
    void contaSemLancamentosNaoDeveTerMovimentos() {
        assertThat(contas.movimentosDaConta(poupanca.getId())).isEmpty();
    }

    @Test
    void deveTrazerOsMovimentosDasContasDoUsuarioEmUmaConsultaSemAsDoOutro() {
        List<MovimentoPorConta> movimentos = contas.movimentosDasContasDoUsuario(dono.getId());

        assertThat(movimentos).hasSize(3);
        assertThat(movimentos).extracting(MovimentoPorConta::getContaId)
                .containsOnly(corrente.getId(), cartao.getId());
    }

    @Test
    void deveListarSoAsContasDoUsuario() {
        assertThat(contas.findByUsuarioId(dono.getId(), Sort.by("nome")))
                .extracting(Conta::getNome)
                .containsExactly("Cartão Nubank", "Conta corrente", "Poupança");
        assertThat(contas.findByUsuarioId(outro.getId(), Sort.by("nome")))
                .extracting(Conta::getNome)
                .containsExactly("Conta do outro");
    }

    @Test
    void buscarPorIdSoEncontraAContaDoProprioUsuario() {
        assertThat(contas.findByIdAndUsuarioId(contaDoOutro.getId(), outro.getId())).isPresent();
        assertThat(contas.findByIdAndUsuarioId(contaDoOutro.getId(), dono.getId())).isEmpty();
    }

    private void lancar(String descricao, String valor, TipoLancamento tipo,
                        Conta conta, Categoria categoria) {
        lancamentos.save(new Lancamento(descricao, new BigDecimal(valor),
                LocalDate.of(2026, 10, 1), tipo, conta, categoria));
    }

    private Map<TipoLancamento, BigDecimal> porTipo(List<MovimentoPorConta> movimentos) {
        return movimentos.stream()
                .collect(Collectors.toMap(MovimentoPorConta::getTipo, MovimentoPorConta::getTotal));
    }
}
