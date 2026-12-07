package com.example.fintrack.conta;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;
import org.springframework.test.util.ReflectionTestUtils;

import com.example.fintrack.lancamento.TipoLancamento;

@ExtendWith(MockitoExtension.class)
class ContaServicoTest {

    private record Movimento(UUID contaId, TipoLancamento tipo, BigDecimal total)
            implements MovimentoPorConta {

        @Override
        public UUID getContaId() {
            return contaId;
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
    private ContaRepository repositorio;

    @InjectMocks
    private ContaServico servico;

    /** O id é gerado pelo banco, então nos testes ele é definido por reflexão. */
    private Conta contaComId(UUID id, String nome, String saldoInicial) {
        Conta conta = new Conta(nome, new BigDecimal(saldoInicial));
        ReflectionTestUtils.setField(conta, "id", id);
        return conta;
    }

    // ---------- cálculo do saldo ----------

    @Test
    void saldoEIgualAoInicialQuandoNaoHaMovimentos() {
        assertThat(ContaServico.calcularSaldo(new BigDecimal("1000.00"), List.of()))
                .isEqualByComparingTo("1000.00");
    }

    @Test
    void receitasSomamEDespesasSubtraemDoSaldo() {
        List<MovimentoPorConta> movimentos = List.of(
                new Movimento(null, TipoLancamento.RECEITA, new BigDecimal("500.00")),
                new Movimento(null, TipoLancamento.DESPESA, new BigDecimal("150.90")));

        assertThat(ContaServico.calcularSaldo(new BigDecimal("1000.00"), movimentos))
                .isEqualByComparingTo("1349.10");
    }

    @Test
    void saldoPodeFicarNegativo() {
        List<MovimentoPorConta> movimentos = List.of(
                new Movimento(null, TipoLancamento.DESPESA, new BigDecimal("300.00")));

        assertThat(ContaServico.calcularSaldo(new BigDecimal("100.00"), movimentos))
                .isEqualByComparingTo("-200.00");
    }

    // ---------- listagem ----------

    @Test
    void deveListarContasComSaldoCalculadoEmUmaUnicaConsultaDeMovimentos() {
        UUID idA = UUID.randomUUID();
        UUID idB = UUID.randomUUID();
        when(repositorio.findAll(any(Sort.class))).thenReturn(List.of(
                contaComId(idA, "Corrente", "1000.00"),
                contaComId(idB, "Poupança", "200.00")));
        when(repositorio.movimentosDeTodasAsContas()).thenReturn(List.of(
                new Movimento(idA, TipoLancamento.RECEITA, new BigDecimal("500.00")),
                new Movimento(idA, TipoLancamento.DESPESA, new BigDecimal("150.90"))));

        List<ContaResponse> contas = servico.listarComSaldo();

        assertThat(contas).extracting(ContaResponse::nome).containsExactly("Corrente", "Poupança");
        assertThat(contas.get(0).saldoAtual()).isEqualByComparingTo("1349.10");
        assertThat(contas.get(1).saldoAtual()).isEqualByComparingTo("200.00");
        verify(repositorio, times(1)).movimentosDeTodasAsContas();
        verify(repositorio, never()).movimentosDaConta(any());
    }

    // ---------- consulta, criação e alteração ----------

    @Test
    void deveDetalharContaComSaldoAtual() {
        UUID id = UUID.randomUUID();
        when(repositorio.findById(id)).thenReturn(Optional.of(contaComId(id, "Corrente", "1000.00")));
        when(repositorio.movimentosDaConta(id)).thenReturn(List.of(
                new Movimento(id, TipoLancamento.DESPESA, new BigDecimal("300.00"))));

        ContaResponse conta = servico.detalhar(id);

        assertThat(conta.saldoInicial()).isEqualByComparingTo("1000.00");
        assertThat(conta.saldoAtual()).isEqualByComparingTo("700.00");
    }

    @Test
    void deveLancarExcecaoAoBuscarContaInexistente() {
        UUID id = UUID.randomUUID();
        when(repositorio.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servico.buscar(id))
                .isInstanceOf(ContaNaoEncontradaException.class)
                .hasMessageContaining(id.toString());
    }

    @Test
    void contaRecemCriadaTemSaldoAtualIgualAoInicial() {
        when(repositorio.save(any(Conta.class))).thenAnswer(inv -> inv.getArgument(0));

        ContaResponse conta = servico.criar("Carteira", new BigDecimal("50.00"));

        assertThat(conta.nome()).isEqualTo("Carteira");
        assertThat(conta.saldoInicial()).isEqualByComparingTo("50.00");
        assertThat(conta.saldoAtual()).isEqualByComparingTo("50.00");
    }

    @Test
    void deveAtualizarNomeESaldoInicial() {
        UUID id = UUID.randomUUID();
        Conta existente = contaComId(id, "Corrente", "1000.00");
        when(repositorio.findById(id)).thenReturn(Optional.of(existente));

        ContaResponse conta = servico.atualizar(id, "Conta principal", new BigDecimal("2000.00"));

        assertThat(existente.getNome()).isEqualTo("Conta principal");
        assertThat(conta.saldoInicial()).isEqualByComparingTo("2000.00");
        assertThat(conta.saldoAtual()).isEqualByComparingTo("2000.00");
    }

    // ---------- remoção ----------

    @Test
    void deveRemoverEForcarOFlushNessaOrdem() {
        UUID id = UUID.randomUUID();
        Conta existente = contaComId(id, "Corrente", "1000.00");
        when(repositorio.findById(id)).thenReturn(Optional.of(existente));

        servico.remover(id);

        InOrder ordem = inOrder(repositorio);
        ordem.verify(repositorio).delete(existente);
        ordem.verify(repositorio).flush();
    }

    @Test
    void naoDeveRemoverQuandoAContaNaoExiste() {
        UUID id = UUID.randomUUID();
        when(repositorio.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servico.remover(id))
                .isInstanceOf(ContaNaoEncontradaException.class);

        verify(repositorio, never()).delete(any());
    }
}