package com.example.fintrack.lancamento;

import java.math.BigDecimal;

public interface TotalPorTipo {

    TipoLancamento getTipo();

    BigDecimal getTotal();
}