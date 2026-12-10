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
import com.example.fintrack.usuario.Usuario;
import com.example.fintrack.usuario.UsuarioRepository;

@Service
@Transactional(readOnly = true)
public class ContaServico {

    private final ContaRepository repositorio;
    private final UsuarioRepository usuarios;

    public ContaServico(ContaRepository repositorio, UsuarioRepository usuarios) {
        this.repositorio = repositorio;
        this.usuarios = usuarios;
    }

    public List<ContaResponse> listarComSaldo(UUID usuarioId) {
        Map<UUID, List<MovimentoPorConta>> movimentos = repositorio.movimentosDasContasDoUsuario(usuarioId).stream()
                .collect(Collectors.groupingBy(MovimentoPorConta::getContaId));

        return repositorio.findByUsuarioId(usuarioId, Sort.by("nome")).stream()
                .map(conta -> ContaResponse.de(conta,
                        calcularSaldo(conta.getSaldoInicial(),
                                movimentos.getOrDefault(conta.getId(), List.of()))))
                .toList();
    }

    public ContaResponse detalhar(UUID usuarioId, UUID id) {
        return resposta(buscar(usuarioId, id));
    }

    /**
     * Busca a conta só entre as do usuário. Conta de outro usuário dá a mesma exceção
     * (404) que conta inexistente: a resposta não revela que a conta existe.
     */
    public Conta buscar(UUID usuarioId, UUID id) {
        return repositorio.findByIdAndUsuarioId(id, usuarioId)
                .orElseThrow(() -> new ContaNaoEncontradaException(id));
    }

    @Transactional
    public ContaResponse criar(UUID usuarioId, String nome, BigDecimal saldoInicial) {
        // getReferenceById não faz SELECT: só precisamos do id para preencher conta.usuario_id
        Usuario dono = usuarios.getReferenceById(usuarioId);
        return resposta(repositorio.save(new Conta(nome, saldoInicial, dono)));
    }

    @Transactional
    public ContaResponse atualizar(UUID usuarioId, UUID id, String nome, BigDecimal saldoInicial) {
        Conta conta = buscar(usuarioId, id);
        conta.atualizar(nome, saldoInicial);
        return resposta(conta);
    }

    @Transactional
    public void remover(UUID usuarioId, UUID id) {
        repositorio.delete(buscar(usuarioId, id));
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