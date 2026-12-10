package com.example.fintrack.conta;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ContaRepository extends JpaRepository<Conta, UUID> {

    /** Só encontra a conta se ela for do usuário; conta de outro usuário = não encontrada. */
    Optional<Conta> findByIdAndUsuarioId(UUID id, UUID usuarioId);

    List<Conta> findByUsuarioId(UUID usuarioId, Sort ordem);

    @Query("""
            select l.conta.id as contaId, l.tipo as tipo, sum(l.valor) as total
              from Lancamento l
             where l.conta.usuario.id = :usuarioId
             group by l.conta.id, l.tipo
            """)
    List<MovimentoPorConta> movimentosDasContasDoUsuario(@Param("usuarioId") UUID usuarioId);

    @Query("""
            select l.conta.id as contaId, l.tipo as tipo, sum(l.valor) as total
              from Lancamento l
             where l.conta.id = :contaId
             group by l.conta.id, l.tipo
            """)
    List<MovimentoPorConta> movimentosDaConta(@Param("contaId") UUID contaId);
}
