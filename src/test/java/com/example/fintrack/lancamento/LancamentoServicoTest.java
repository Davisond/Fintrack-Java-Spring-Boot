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

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentMatchers;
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
import com.example.fintrack.usuario.Usuario;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

@ExtendWith(MockitoExtension.class)
class LancamentoServicoTest {

    @Mock
    private LancamentoRepository repositorio;

    @Mock
    private ContaServico contaServico;

    @Mock
    private CategoriaServico categoriaServico;

    /** Registro de métricas de verdade, em memória: dá para ler o valor do contador depois. */
    private final SimpleMeterRegistry metricas = new SimpleMeterRegistry();

    private LancamentoServico servico;

    @BeforeEach
    void criarServico() {
        // montado à mão (e não com @InjectMocks) porque o MeterRegistry não é um mock
        servico = new LancamentoServico(repositorio, contaServico, categoriaServico, metricas);
    }

    private static final UUID USUARIO = UUID.fromString("00000000-0000-0000-0000-0000000000d1");

    private final UUID contaId = UUID.randomUUID();
    private final UUID categoriaId = UUID.randomUUID();
    private final Conta conta = new Conta("Corrente", new BigDecimal("1000.00"),
            new Usuario("dono@teste.com", "hash-qualquer"));
    private final Categoria categoria = new Categoria("Mercado", "#FF8800");

    private Lancamento lancamentoExistente() {
        return new Lancamento("Antigo", new BigDecimal("10.00"), LocalDate.of(2026, 9, 1),
                TipoLancamento.DESPESA, conta, categoria);
    }

    @Test
    void deveCriarLancamentoQuandoContaDoUsuarioECategoriaExistem() {
        when(contaServico.buscar(USUARIO, contaId)).thenReturn(conta);
        when(categoriaServico.buscar(categoriaId)).thenReturn(categoria);
        when(repositorio.save(any(Lancamento.class))).thenAnswer(inv -> inv.getArgument(0));

        LancamentoResponse resposta = servico.criar(USUARIO, "Mercado", new BigDecimal("150.90"),
                LocalDate.of(2026, 10, 1), TipoLancamento.DESPESA, contaId, categoriaId);

        assertThat(resposta.descricao()).isEqualTo("Mercado");
        assertThat(resposta.valor()).isEqualByComparingTo("150.90");
        assertThat(resposta.contaNome()).isEqualTo("Corrente");
        assertThat(resposta.categoriaNome()).isEqualTo("Mercado");
        verify(repositorio).save(any(Lancamento.class));
    }

    @Test
    void deveContarLancamentosCriadosPorTipo() {
        when(contaServico.buscar(USUARIO, contaId)).thenReturn(conta);
        when(categoriaServico.buscar(categoriaId)).thenReturn(categoria);
        when(repositorio.save(any(Lancamento.class))).thenAnswer(inv -> inv.getArgument(0));

        servico.criar(USUARIO, "Mercado", new BigDecimal("150.90"),
                LocalDate.of(2026, 10, 1), TipoLancamento.DESPESA, contaId, categoriaId);
        servico.criar(USUARIO, "Feira", new BigDecimal("40.00"),
                LocalDate.of(2026, 10, 2), TipoLancamento.DESPESA, contaId, categoriaId);
        servico.criar(USUARIO, "Salário", new BigDecimal("5000.00"),
                LocalDate.of(2026, 10, 5), TipoLancamento.RECEITA, contaId, categoriaId);

        assertThat(contagem(TipoLancamento.DESPESA)).isEqualTo(2.0);
        assertThat(contagem(TipoLancamento.RECEITA)).isEqualTo(1.0);
    }

    @Test
    void naoDeveGravarNemContarQuandoAContaNaoExisteOuEDeOutroUsuario() {
        when(contaServico.buscar(USUARIO, contaId)).thenThrow(new ContaNaoEncontradaException(contaId));

        assertThatThrownBy(() -> servico.criar(USUARIO, "Mercado", new BigDecimal("150.90"),
                LocalDate.of(2026, 10, 1), TipoLancamento.DESPESA, contaId, categoriaId))
                .isInstanceOf(ContaNaoEncontradaException.class);

        verify(repositorio, never()).save(any());
        assertThat(metricas.find(LancamentoServico.METRICA_CRIADOS).counter()).isNull();
    }

    private double contagem(TipoLancamento tipo) {
        return metricas.get(LancamentoServico.METRICA_CRIADOS).tag("tipo", tipo.name()).counter().count();
    }

    @Test
    void deveLancarExcecaoAoDetalharLancamentoInexistenteOuDeOutroUsuario() {
        UUID id = UUID.randomUUID();
        when(repositorio.findByIdAndContaUsuarioId(id, USUARIO)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servico.detalhar(USUARIO, id))
                .isInstanceOf(LancamentoNaoEncontradoException.class)
                .hasMessageContaining(id.toString());
        verify(repositorio, never()).findById(any());
    }

    @Test
    void deveAtualizarOsDadosDoLancamentoExistente() {
        UUID id = UUID.randomUUID();
        Lancamento existente = lancamentoExistente();
        when(repositorio.findByIdAndContaUsuarioId(id, USUARIO)).thenReturn(Optional.of(existente));
        when(contaServico.buscar(USUARIO, contaId)).thenReturn(conta);
        when(categoriaServico.buscar(categoriaId)).thenReturn(categoria);

        LancamentoResponse resposta = servico.atualizar(USUARIO, id, "Novo", new BigDecimal("99.90"),
                LocalDate.of(2026, 10, 2), TipoLancamento.RECEITA, contaId, categoriaId);

        assertThat(resposta.descricao()).isEqualTo("Novo");
        assertThat(resposta.tipo()).isEqualTo(TipoLancamento.RECEITA);
        assertThat(existente.getDescricao()).isEqualTo("Novo");
        assertThat(existente.getValor()).isEqualByComparingTo("99.90");
    }

    @Test
    void naoDeveMoverLancamentoParaContaDeOutroUsuario() {
        UUID id = UUID.randomUUID();
        UUID contaDoOutro = UUID.randomUUID();
        Lancamento existente = lancamentoExistente();
        when(repositorio.findByIdAndContaUsuarioId(id, USUARIO)).thenReturn(Optional.of(existente));
        when(contaServico.buscar(USUARIO, contaDoOutro)).thenThrow(new ContaNaoEncontradaException(contaDoOutro));

        assertThatThrownBy(() -> servico.atualizar(USUARIO, id, "Novo", new BigDecimal("99.90"),
                LocalDate.of(2026, 10, 2), TipoLancamento.RECEITA, contaDoOutro, categoriaId))
                .isInstanceOf(ContaNaoEncontradaException.class);
        assertThat(existente.getDescricao()).isEqualTo("Antigo");
    }

    @Test
    void deveRemoverLancamentoExistente() {
        UUID id = UUID.randomUUID();
        Lancamento existente = lancamentoExistente();
        when(repositorio.findByIdAndContaUsuarioId(id, USUARIO)).thenReturn(Optional.of(existente));

        servico.remover(USUARIO, id);

        verify(repositorio).delete(existente);
    }

    @Test
    void naoDeveRemoverQuandoOLancamentoNaoExisteOuEDeOutroUsuario() {
        UUID id = UUID.randomUUID();
        when(repositorio.findByIdAndContaUsuarioId(id, USUARIO)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servico.remover(USUARIO, id))
                .isInstanceOf(LancamentoNaoEncontradoException.class);

        verify(repositorio, never()).delete(any(Lancamento.class));
    }

    @Test
    void deveRejeitarOrdenacaoPorCampoNaoPermitidoSemConsultarOBanco() {
        var filtro = new FiltroLancamento(null, null, null, null, null);
        var pagina = PageRequest.of(0, 10, Sort.by("conta.saldoInicial"));

        assertThatThrownBy(() -> servico.pesquisar(USUARIO, filtro, pagina))
                .isInstanceOf(ParametroInvalidoException.class);

        verifyNoInteractions(repositorio);
    }

    @Test
    void devePesquisarEConverterAPaginaParaDto() {
        Pageable pageable = PageRequest.of(0, 20, Sort.by("data").descending());
        Lancamento existente = lancamentoExistente();
        when(repositorio.findAll(ArgumentMatchers.<Specification<Lancamento>>any(), eq(pageable)))
                .thenReturn(new PageImpl<>(List.of(existente), pageable, 1));

        PaginaResponse<LancamentoResponse> resposta = servico.pesquisar(USUARIO,
                new FiltroLancamento(null, null, null, null, null), pageable);

        assertThat(resposta.conteudo()).hasSize(1);
        assertThat(resposta.totalElementos()).isEqualTo(1);
        assertThat(resposta.conteudo().get(0).contaNome()).isEqualTo("Corrente");
    }
}
