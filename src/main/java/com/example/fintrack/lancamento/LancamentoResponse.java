package com.example.fintrack.lancamento;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record LancamentoResponse(
        UUID id,
        String descricao,
        BigDecimal valor,
        LocalDate data,
        TipoLancamento tipo,
        UUID contaId,
        String contaNome,
        UUID categoriaId,
        String categoriaNome) {

    public static LancamentoResponse de(Lancamento l) {
        return new LancamentoResponse(
                l.getId(), l.getDescricao(), l.getValor(), l.getData(), l.getTipo(),
                l.getConta().getId(), l.getConta().getNome(),
                l.getCategoria().getId(), l.getCategoria().getNome());
    }
}