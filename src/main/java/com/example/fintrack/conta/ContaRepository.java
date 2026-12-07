package com.example.fintrack.conta;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ContaRepository extends JpaRepository<Conta, UUID> {

    @Query("""
            select l.conta.id as contaId, l.tipo as tipo, sum(l.valor) as total
              from Lancamento l
             group by l.conta.id, l.tipo
            """)
    List<MovimentoPorConta> movimentosDeTodasAsContas();

    @Query("""
            select l.conta.id as contaId, l.tipo as tipo, sum(l.valor) as total
              from Lancamento l
             where l.conta.id = :contaId
             group by l.conta.id, l.tipo
            """)
    List<MovimentoPorConta> movimentosDaConta(@Param("contaId") UUID contaId);
}