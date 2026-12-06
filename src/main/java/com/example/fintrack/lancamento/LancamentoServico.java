package com.example.fintrack.lancamento;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.fintrack.categoria.Categoria;
import com.example.fintrack.categoria.CategoriaServico;
import com.example.fintrack.conta.Conta;
import com.example.fintrack.conta.ContaServico;
import java.util.Set;

import org.springframework.data.domain.Pageable;

import com.example.fintrack.comum.PaginaResponse;
import com.example.fintrack.comum.ParametroInvalidoException;


@Service
@Transactional(readOnly = true)
public class LancamentoServico {

    private final LancamentoRepository repositorio;
    private final ContaServico contaServico;
    private final CategoriaServico categoriaServico;
    private static final Set<String> CAMPOS_ORDENAVEIS = Set.of("data", "valor", "descricao", "tipo");

    public LancamentoServico(LancamentoRepository repositorio,
                             ContaServico contaServico,
                             CategoriaServico categoriaServico) {
        this.repositorio = repositorio;
        this.contaServico = contaServico;
        this.categoriaServico = categoriaServico;
    }

    public PaginaResponse<LancamentoResponse> pesquisar(FiltroLancamento filtro, Pageable pageable) {
        pageable.getSort().forEach(ordem -> {
            if (!CAMPOS_ORDENAVEIS.contains(ordem.getProperty())) {
                throw new ParametroInvalidoException("Campo de ordenação inválido: "
                        + ordem.getProperty() + ". Permitidos: " + CAMPOS_ORDENAVEIS);
            }
        });
        return PaginaResponse.de(
                repositorio.findAll(LancamentoSpecs.comFiltro(filtro), pageable),
                LancamentoResponse::de);
    }

    public boolean temLancamentos() {
        return repositorio.count() > 0;
    }

    public LancamentoResponse detalhar(UUID id) {
        return LancamentoResponse.de(buscar(id));
    }

    @Transactional
    public LancamentoResponse criar(String descricao, BigDecimal valor, LocalDate data,
                                    TipoLancamento tipo, UUID contaId, UUID categoriaId) {
        Conta conta = contaServico.buscar(contaId);
        Categoria categoria = categoriaServico.buscar(categoriaId);
        Lancamento salvo = repositorio.save(
                new Lancamento(descricao, valor, data, tipo, conta, categoria));
        return LancamentoResponse.de(salvo);
    }

    @Transactional
    public LancamentoResponse atualizar(UUID id, String descricao, BigDecimal valor, LocalDate data,
                                        TipoLancamento tipo, UUID contaId, UUID categoriaId) {
        Lancamento lancamento = buscar(id);
        Conta conta = contaServico.buscar(contaId);
        Categoria categoria = categoriaServico.buscar(categoriaId);
        lancamento.atualizar(descricao, valor, data, tipo, conta, categoria);
        return LancamentoResponse.de(lancamento);
    }

    @Transactional
    public void remover(UUID id) {
        repositorio.delete(buscar(id));
    }

    private Lancamento buscar(UUID id) {
        return repositorio.findById(id)
                .orElseThrow(() -> new LancamentoNaoEncontradoException(id));
    }
}