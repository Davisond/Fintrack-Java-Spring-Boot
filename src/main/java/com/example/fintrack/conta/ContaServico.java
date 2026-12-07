package com.example.fintrack.conta;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.fintrack.lancamento.TipoLancamento;

@Service
@Transactional(readOnly = true)
public class ContaServico {

    private final ContaRepository repositorio;

    public ContaServico(ContaRepository repositorio) {
        this.repositorio = repositorio;
    }

    public List<ContaResponse> listarComSaldo() {
        Map<UUID, List<MovimentoPorConta>> movimentos = repositorio.movimentosDeTodasAsContas().stream()
                .collect(Collectors.groupingBy(MovimentoPorConta::getContaId));

        return repositorio.findAll(Sort.by("nome")).stream()
                .map(conta -> ContaResponse.de(conta,
                        calcularSaldo(conta.getSaldoInicial(),
                                movimentos.getOrDefault(conta.getId(), List.of()))))
                .toList();
    }

    public ContaResponse detalhar(UUID id) {
        return resposta(buscar(id));
    }

    public Conta buscar(UUID id) {
        return repositorio.findById(id)
                .orElseThrow(() -> new ContaNaoEncontradaException(id));
    }

    @Transactional
    public ContaResponse criar(String nome, BigDecimal saldoInicial) {
        return resposta(repositorio.save(new Conta(nome, saldoInicial)));
    }

    @Transactional
    public ContaResponse atualizar(UUID id, String nome, BigDecimal saldoInicial) {
        Conta conta = buscar(id);
        conta.atualizar(nome, saldoInicial);
        return resposta(conta);
    }

    @Transactional
    public void remover(UUID id) {
        repositorio.delete(buscar(id));
        repositorio.flush();
    }

    private ContaResponse resposta(Conta conta) {
        BigDecimal saldo = calcularSaldo(conta.getSaldoInicial(),
                repositorio.movimentosDaConta(conta.getId()));
        return ContaResponse.de(conta, saldo);
    }

    static BigDecimal calcularSaldo(BigDecimal saldoInicial, List<MovimentoPorConta> movimentos) {
        BigDecimal saldo = saldoInicial;
        for (MovimentoPorConta movimento : movimentos) {
            saldo = movimento.getTipo() == TipoLancamento.RECEITA
                    ? saldo.add(movimento.getTotal())
                    : saldo.subtract(movimento.getTotal());
        }
        return saldo;
    }
}