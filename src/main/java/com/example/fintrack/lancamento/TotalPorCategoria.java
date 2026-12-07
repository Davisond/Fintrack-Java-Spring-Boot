package com.example.fintrack.lancamento;

import java.math.BigDecimal;
import java.util.UUID;

public interface TotalPorCategoria {

    UUID getCategoriaId();

    String getCategoria();

    String getCor();

    TipoLancamento getTipo();

    BigDecimal getTotal();
}