package com.example.fintrack.relatorio;

import java.math.BigDecimal;
import java.util.List;

public record RelatorioMensalResponse(
        int ano,
        int mes,
        BigDecimal totalReceitas,
        BigDecimal totalDespesas,
        List<TotalCategoriaResponse> porCategoria) {
}