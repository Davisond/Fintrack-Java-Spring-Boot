package com.example.fintrack.lancamento;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LancamentoRepository
        extends JpaRepository<Lancamento, UUID>, JpaSpecificationExecutor<Lancamento> {

    @Override
    @EntityGraph(attributePaths = { "conta", "categoria" }) //problema n+1 do JPA
    Page<Lancamento> findAll(Specification<Lancamento> spec, Pageable pageable);

    @Override
    @EntityGraph(attributePaths = { "conta", "categoria" })
    Optional<Lancamento> findById(UUID id);

    /** Só encontra o lançamento se a conta dele for do usuário. */
    @EntityGraph(attributePaths = { "conta", "categoria" })
    Optional<Lancamento> findByIdAndContaUsuarioId(UUID id, UUID usuarioId);





    
        @Query("""
            select l.tipo as tipo, sum(l.valor) as total
              from Lancamento l
             where l.conta.usuario.id = :usuarioId
               and l.data between :inicio and :fim
             group by l.tipo
            """)
    List<TotalPorTipo> totaisPorTipo(@Param("usuarioId") UUID usuarioId,
                                     @Param("inicio") LocalDate inicio,
                                     @Param("fim") LocalDate fim);

    @Query("""
            select c.id as categoriaId, c.nome as categoria, c.cor as cor,
                   l.tipo as tipo, sum(l.valor) as total
              from Lancamento l
              join l.categoria c
             where l.conta.usuario.id = :usuarioId
               and l.data between :inicio and :fim
             group by c.id, c.nome, c.cor, l.tipo
             order by sum(l.valor) desc
            """)
    List<TotalPorCategoria> totaisPorCategoria(@Param("usuarioId") UUID usuarioId,
                                               @Param("inicio") LocalDate inicio,
                                               @Param("fim") LocalDate fim);
}