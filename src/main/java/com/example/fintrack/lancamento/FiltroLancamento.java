package com.example.fintrack.lancamento;

import java.time.LocalDate;
import java.util.UUID;

public record FiltroLancamento(
        UUID contaId,
        UUID categoriaId,
        TipoLancamento tipo,
        LocalDate de,
        LocalDate ate) {
}