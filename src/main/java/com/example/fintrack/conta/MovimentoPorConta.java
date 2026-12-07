package com.example.fintrack.conta;

import java.math.BigDecimal;
import java.util.UUID;

import com.example.fintrack.lancamento.TipoLancamento;

public interface MovimentoPorConta {

    UUID getContaId();

    TipoLancamento getTipo();

    BigDecimal getTotal();
}