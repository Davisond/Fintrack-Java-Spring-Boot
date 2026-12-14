package com.example.fintrack.lancamento;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.fintrack.categoria.Categoria;
import com.example.fintrack.categoria.CategoriaServico;
import com.example.fintrack.comum.PaginaResponse;
import com.example.fintrack.comum.ParametroInvalidoException;
import com.example.fintrack.conta.Conta;
import com.example.fintrack.conta.ContaServico;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

@Service
@Transactional(readOnly = true)
public class LancamentoServico {

    private static final Logger log = LoggerFactory.getLogger(LancamentoServico.class);

    private static final Set<String> CAMPOS_ORDENAVEIS = Set.of("data", "valor", "descricao", "tipo");

    /** Nome da métrica no /actuator/metrics. */
    static final String METRICA_CRIADOS = "fintrack.lancamentos.criados";

    private final LancamentoRepository repositorio;
    private final ContaServico contaServico;
    private final CategoriaServico categoriaServico;
    private final MeterRegistry metricas;

    public LancamentoServico(LancamentoRepository repositorio,
                             ContaServico contaServico,
                             CategoriaServico categoriaServico,
                             MeterRegistry metricas) {
        this.repositorio = repositorio;
        this.contaServico = contaServico;
        this.categoriaServico = categoriaServico;
        this.metricas = metricas;
    }

    public PaginaResponse<LancamentoResponse> pesquisar(UUID usuarioId, FiltroLancamento filtro, Pageable pageable) {
        pageable.getSort().forEach(ordem -> {
            if (!CAMPOS_ORDENAVEIS.contains(ordem.getProperty())) {
                throw new ParametroInvalidoException("Campo de ordenação inválido: "
                        + ordem.getProperty() + ". Permitidos: " + CAMPOS_ORDENAVEIS);
            }
        });
        // o filtro de dono vem sempre, os filtros da requisição são somados a ele
        var consulta = LancamentoSpecs.doUsuario(usuarioId).and(LancamentoSpecs.comFiltro(filtro));
        return PaginaResponse.de(repositorio.findAll(consulta, pageable), LancamentoResponse::de);
    }

    /** Usado só pelos dados de exemplo: existe algum lançamento no banco, de qualquer usuário? */
    public boolean temLancamentos() {
        return repositorio.count() > 0;
    }

    public LancamentoResponse detalhar(UUID usuarioId, UUID id) {
        return LancamentoResponse.de(buscar(usuarioId, id));
    }

    @Transactional
    public LancamentoResponse criar(UUID usuarioId, String descricao, BigDecimal valor, LocalDate data,
                                    TipoLancamento tipo, UUID contaId, UUID categoriaId) {
        // conta de outro usuário: ContaNaoEncontradaException (404), igual a conta inexistente
        Conta conta = contaServico.buscar(usuarioId, contaId);
        Categoria categoria = categoriaServico.buscar(categoriaId);
        Lancamento salvo = repositorio.save(
                new Lancamento(descricao, valor, data, tipo, conta, categoria));
        contadorDeCriados(tipo).increment();
        // só o id e o tipo: descrição e valor são dados financeiros da pessoa
        log.debug("Lançamento criado: id={}, tipo={}", salvo.getId(), tipo);
        return LancamentoResponse.de(salvo);
    }

    @Transactional
    public LancamentoResponse atualizar(UUID usuarioId, UUID id, String descricao, BigDecimal valor,
                                        LocalDate data, TipoLancamento tipo, UUID contaId, UUID categoriaId) {
        Lancamento lancamento = buscar(usuarioId, id);
        // a conta nova também precisa ser do usuário: não dá para mover um lançamento para a conta de outro
        Conta conta = contaServico.buscar(usuarioId, contaId);
        Categoria categoria = categoriaServico.buscar(categoriaId);
        lancamento.atualizar(descricao, valor, data, tipo, conta, categoria);
        return LancamentoResponse.de(lancamento);
    }

    @Transactional
    public void remover(UUID usuarioId, UUID id) {
        repositorio.delete(buscar(usuarioId, id));
    }

    /**
     * Um contador por tipo (tag "tipo" = RECEITA ou DESPESA). O register devolve o mesmo
     * contador se ele já existir, então chamar a cada criação não cria contadores repetidos.
     */
    private Counter contadorDeCriados(TipoLancamento tipo) {
        return Counter.builder(METRICA_CRIADOS)
                .description("Lançamentos criados desde que a aplicação subiu")
                .tag("tipo", tipo.name())
                .register(metricas);
    }

    private Lancamento buscar(UUID usuarioId, UUID id) {
        return repositorio.findByIdAndContaUsuarioId(id, usuarioId)
                .orElseThrow(() -> new LancamentoNaoEncontradoException(id));
    }
}
