package com.example.fintrack.conta;

import java.math.BigDecimal;
import java.util.UUID;

public record ContaResponse(UUID id, String nome, BigDecimal saldoInicial, BigDecimal saldoAtual) {

    static ContaResponse de(Conta conta, BigDecimal saldoAtual) {
        return new ContaResponse(conta.getId(), conta.getNome(), conta.getSaldoInicial(), saldoAtual);
    }
}