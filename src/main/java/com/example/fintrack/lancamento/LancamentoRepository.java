package com.example.fintrack.lancamento;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface LancamentoRepository
        extends JpaRepository<Lancamento, UUID>, JpaSpecificationExecutor<Lancamento> {

    @Override
    @EntityGraph(attributePaths = { "conta", "categoria" }) //problema n+1 do JPA
    Page<Lancamento> findAll(Specification<Lancamento> spec, Pageable pageable);

    @Override
    @EntityGraph(attributePaths = { "conta", "categoria" })
    Optional<Lancamento> findById(UUID id);
}