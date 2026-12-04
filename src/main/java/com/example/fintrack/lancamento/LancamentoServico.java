package com.example.fintrack.lancamento;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.fintrack.categoria.Categoria;
import com.example.fintrack.categoria.CategoriaServico;
import com.example.fintrack.conta.Conta;
import com.example.fintrack.conta.ContaServico;

@Service
@Transactional(readOnly = true)
public class LancamentoServico {

    private final LancamentoRepository repositorio;
    private final ContaServico contaServico;
    private final CategoriaServico categoriaServico;

    public LancamentoServico(LancamentoRepository repositorio,
                             ContaServico contaServico,
                             CategoriaServico categoriaServico) {
        this.repositorio = repositorio;
        this.contaServico = contaServico;
        this.categoriaServico = categoriaServico;
    }

    public List<LancamentoResponse> listar() {
        return repositorio.findAll(Sort.by("data").descending()).stream()
                .map(LancamentoResponse::de)
                .toList();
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