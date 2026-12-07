package com.example.fintrack.lancamento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentMatchers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import com.example.fintrack.categoria.Categoria;
import com.example.fintrack.categoria.CategoriaServico;
import com.example.fintrack.comum.PaginaResponse;
import com.example.fintrack.comum.ParametroInvalidoException;
import com.example.fintrack.conta.Conta;
import com.example.fintrack.conta.ContaNaoEncontradaException;
import com.example.fintrack.conta.ContaServico;

@ExtendWith(MockitoExtension.class)
class LancamentoServicoTest {

    @Mock
    private LancamentoRepository repositorio;

    @Mock
    private ContaServico contaServico;

    @Mock
    private CategoriaServico categoriaServico;

    @InjectMocks
    private LancamentoServico servico;

    private final UUID contaId = UUID.randomUUID();
    private final UUID categoriaId = UUID.randomUUID();
    private final Conta conta = new Conta("Corrente", new BigDecimal("1000.00"));
    private final Categoria categoria = new Categoria("Mercado", "#FF8800");

    private Lancamento lancamentoExistente() {
        return new Lancamento("Antigo", new BigDecimal("10.00"), LocalDate.of(2026, 9, 1),
                TipoLancamento.DESPESA, conta, categoria);
    }

    @Test
    void deveCriarLancamentoQuandoContaECategoriaExistem() {
        when(contaServico.buscar(contaId)).thenReturn(conta);
        when(categoriaServico.buscar(categoriaId)).thenReturn(categoria);
        when(repositorio.save(any(Lancamento.class))).thenAnswer(inv -> inv.getArgument(0));

        LancamentoResponse resposta = servico.criar("Mercado", new BigDecimal("150.90"),
                LocalDate.of(2026, 10, 1), TipoLancamento.DESPESA, contaId, categoriaId);

        assertThat(resposta.descricao()).isEqualTo("Mercado");
        assertThat(resposta.valor()).isEqualByComparingTo("150.90");
        assertThat(resposta.contaNome()).isEqualTo("Corrente");
        assertThat(resposta.categoriaNome()).isEqualTo("Mercado");
        verify(repositorio).save(any(Lancamento.class));
    }

    @Test
    void naoDeveGravarQuandoAContaNaoExiste() {
        when(contaServico.buscar(contaId)).thenThrow(new ContaNaoEncontradaException(contaId));

        assertThatThrownBy(() -> servico.criar("Mercado", new BigDecimal("150.90"),
                LocalDate.of(2026, 10, 1), TipoLancamento.DESPESA, contaId, categoriaId))
                .isInstanceOf(ContaNaoEncontradaException.class);

        verify(repositorio, never()).save(any());
    }

    @Test
    void deveLancarExcecaoAoDetalharLancamentoInexistente() {
        UUID id = UUID.randomUUID();
        when(repositorio.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servico.detalhar(id))
                .isInstanceOf(LancamentoNaoEncontradoException.class)
                .hasMessageContaining(id.toString());
    }

    @Test
    void deveAtualizarOsDadosDoLancamentoExistente() {
        UUID id = UUID.randomUUID();
        Lancamento existente = lancamentoExistente();
        when(repositorio.findById(id)).thenReturn(Optional.of(existente));
        when(contaServico.buscar(contaId)).thenReturn(conta);
        when(categoriaServico.buscar(categoriaId)).thenReturn(categoria);

        LancamentoResponse resposta = servico.atualizar(id, "Novo", new BigDecimal("99.90"),
                LocalDate.of(2026, 10, 2), TipoLancamento.RECEITA, contaId, categoriaId);

        assertThat(resposta.descricao()).isEqualTo("Novo");
        assertThat(resposta.tipo()).isEqualTo(TipoLancamento.RECEITA);
        assertThat(existente.getDescricao()).isEqualTo("Novo");
        assertThat(existente.getValor()).isEqualByComparingTo("99.90");
    }

    @Test
    void deveRemoverLancamentoExistente() {
        UUID id = UUID.randomUUID();
        Lancamento existente = lancamentoExistente();
        when(repositorio.findById(id)).thenReturn(Optional.of(existente));

        servico.remover(id);

        verify(repositorio).delete(existente);
    }

    @Test
    void naoDeveRemoverQuandoOLancamentoNaoExiste() {
        UUID id = UUID.randomUUID();
        when(repositorio.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servico.remover(id))
                .isInstanceOf(LancamentoNaoEncontradoException.class);

        verify(repositorio, never()).delete(any(Lancamento.class));
    }

    @Test
    void deveRejeitarOrdenacaoPorCampoNaoPermitidoSemConsultarOBanco() {
        var filtro = new FiltroLancamento(null, null, null, null, null);
        var pagina = PageRequest.of(0, 10, Sort.by("conta.saldoInicial"));

        assertThatThrownBy(() -> servico.pesquisar(filtro, pagina))
                .isInstanceOf(ParametroInvalidoException.class);

        verifyNoInteractions(repositorio);
    }

    @Test
    void devePesquisarEConverterAPaginaParaDto() {
        Pageable pageable = PageRequest.of(0, 20, Sort.by("data").descending());
        Lancamento existente = lancamentoExistente();
        when(repositorio.findAll(ArgumentMatchers.<Specification<Lancamento>>any(), eq(pageable)))
                .thenReturn(new PageImpl<>(List.of(existente), pageable, 1));

        PaginaResponse<LancamentoResponse> resposta = servico.pesquisar(
                new FiltroLancamento(null, null, null, null, null), pageable);

        assertThat(resposta.conteudo()).hasSize(1);
        assertThat(resposta.totalElementos()).isEqualTo(1);
        assertThat(resposta.conteudo().get(0).contaNome()).isEqualTo("Corrente");
    }
}