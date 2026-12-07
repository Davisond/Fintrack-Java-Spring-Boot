package com.example.fintrack.relatorio;

import java.math.BigDecimal;
import java.util.UUID;

import com.example.fintrack.lancamento.TipoLancamento;
import com.example.fintrack.lancamento.TotalPorCategoria;

public record TotalCategoriaResponse(
        UUID categoriaId,
        String categoria,
        String cor,
        TipoLancamento tipo,
        BigDecimal total) {

    static TotalCategoriaResponse de(TotalPorCategoria t) {
        return new TotalCategoriaResponse(
                t.getCategoriaId(), t.getCategoria(), t.getCor(), t.getTipo(), t.getTotal());
    }
}