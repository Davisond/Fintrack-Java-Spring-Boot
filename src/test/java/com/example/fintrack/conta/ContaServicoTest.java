package com.example.fintrack.conta;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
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
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;
import org.springframework.test.util.ReflectionTestUtils;

import com.example.fintrack.lancamento.TipoLancamento;
import com.example.fintrack.usuario.Usuario;
import com.example.fintrack.usuario.UsuarioRepository;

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

    private static final UUID USUARIO = UUID.fromString("00000000-0000-0000-0000-0000000000d1");
    private static final Usuario DONO = new Usuario("dono@teste.com", "hash-qualquer");

    @Mock
    private ContaRepository repositorio;

    @Mock
    private UsuarioRepository usuarios;

    @InjectMocks
    private ContaServico servico;

    /** O id é gerado pelo banco, então nos testes ele é definido por reflexão. */
    private Conta contaComId(UUID id, String nome, String saldoInicial) {
        Conta conta = new Conta(nome, new BigDecimal(saldoInicial), DONO);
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
    void deveListarSoAsContasDoUsuarioComSaldoCalculadoEmUmaUnicaConsulta() {
        UUID idA = UUID.randomUUID();
        UUID idB = UUID.randomUUID();
        when(repositorio.findByUsuarioId(eq(USUARIO), any(Sort.class))).thenReturn(List.of(
                contaComId(idA, "Corrente", "1000.00"),
                contaComId(idB, "Poupança", "200.00")));
        when(repositorio.movimentosDasContasDoUsuario(USUARIO)).thenReturn(List.of(
                new Movimento(idA, TipoLancamento.RECEITA, new BigDecimal("500.00")),
                new Movimento(idA, TipoLancamento.DESPESA, new BigDecimal("150.90"))));

        List<ContaResponse> contas = servico.listarComSaldo(USUARIO);

        assertThat(contas).extracting(ContaResponse::nome).containsExactly("Corrente", "Poupança");
        assertThat(contas.get(0).saldoAtual()).isEqualByComparingTo("1349.10");
        assertThat(contas.get(1).saldoAtual()).isEqualByComparingTo("200.00");
        verify(repositorio, times(1)).movimentosDasContasDoUsuario(USUARIO);
        verify(repositorio, never()).movimentosDaConta(any());
        verify(repositorio, never()).findAll(any(Sort.class));
    }

    // ---------- consulta, criação e alteração ----------

    @Test
    void deveDetalharContaComSaldoAtual() {
        UUID id = UUID.randomUUID();
        when(repositorio.findByIdAndUsuarioId(id, USUARIO)).thenReturn(Optional.of(contaComId(id, "Corrente", "1000.00")));
        when(repositorio.movimentosDaConta(id)).thenReturn(List.of(
                new Movimento(id, TipoLancamento.DESPESA, new BigDecimal("300.00"))));

        ContaResponse conta = servico.detalhar(USUARIO, id);

        assertThat(conta.saldoInicial()).isEqualByComparingTo("1000.00");
        assertThat(conta.saldoAtual()).isEqualByComparingTo("700.00");
    }

    @Test
    void deveLancarExcecaoAoBuscarContaInexistente() {
        UUID id = UUID.randomUUID();
        when(repositorio.findByIdAndUsuarioId(id, USUARIO)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servico.buscar(USUARIO, id))
                .isInstanceOf(ContaNaoEncontradaException.class)
                .hasMessageContaining(id.toString());
    }

    @Test
    void contaDeOutroUsuarioDeveSerTratadaComoInexistente() {
        UUID idDaContaDoOutro = UUID.randomUUID();
        // a consulta filtra por dono: para o USUARIO, a conta do outro simplesmente não aparece
        when(repositorio.findByIdAndUsuarioId(idDaContaDoOutro, USUARIO)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servico.detalhar(USUARIO, idDaContaDoOutro))
                .isInstanceOf(ContaNaoEncontradaException.class);
        verify(repositorio, never()).findById(any());
    }

    @Test
    void contaRecemCriadaTemSaldoAtualIgualAoInicial() {
        when(usuarios.getReferenceById(USUARIO)).thenReturn(DONO);
        when(repositorio.save(any(Conta.class))).thenAnswer(inv -> inv.getArgument(0));

        ContaResponse conta = servico.criar(USUARIO, "Carteira", new BigDecimal("50.00"));

        ArgumentCaptor<Conta> salva = ArgumentCaptor.forClass(Conta.class);
        verify(repositorio).save(salva.capture());
        assertThat(salva.getValue().getUsuario()).isSameAs(DONO);
        assertThat(conta.nome()).isEqualTo("Carteira");
        assertThat(conta.saldoInicial()).isEqualByComparingTo("50.00");
        assertThat(conta.saldoAtual()).isEqualByComparingTo("50.00");
    }

    @Test
    void deveAtualizarNomeESaldoInicial() {
        UUID id = UUID.randomUUID();
        Conta existente = contaComId(id, "Corrente", "1000.00");
        when(repositorio.findByIdAndUsuarioId(id, USUARIO)).thenReturn(Optional.of(existente));

        ContaResponse conta = servico.atualizar(USUARIO, id, "Conta principal", new BigDecimal("2000.00"));

        assertThat(existente.getNome()).isEqualTo("Conta principal");
        assertThat(conta.saldoInicial()).isEqualByComparingTo("2000.00");
        assertThat(conta.saldoAtual()).isEqualByComparingTo("2000.00");
    }

    // ---------- remoção ----------

    @Test
    void deveRemoverEForcarOFlushNessaOrdem() {
        UUID id = UUID.randomUUID();
        Conta existente = contaComId(id, "Corrente", "1000.00");
        when(repositorio.findByIdAndUsuarioId(id, USUARIO)).thenReturn(Optional.of(existente));

        servico.remover(USUARIO, id);

        InOrder ordem = inOrder(repositorio);
        ordem.verify(repositorio).delete(existente);
        ordem.verify(repositorio).flush();
    }

    @Test
    void naoDeveRemoverQuandoAContaNaoExisteOuEDeOutroUsuario() {
        UUID id = UUID.randomUUID();
        when(repositorio.findByIdAndUsuarioId(id, USUARIO)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servico.remover(USUARIO, id))
                .isInstanceOf(ContaNaoEncontradaException.class);

        verify(repositorio, never()).delete(any());
    }
}
