package com.example.fintrack.lancamento;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface LancamentoRepository
        extends JpaRepository<Lancamento, UUID>, JpaSpecificationExecutor<Lancamento> {
}