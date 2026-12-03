package com.example.fintrack.lancamento;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface LancamentoRepository extends JpaRepository<Lancamento, UUID> {
}