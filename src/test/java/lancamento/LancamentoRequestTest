package com.example.fintrack.lancamento;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import jakarta.validation.Validation;
import jakarta.validation.Validator;

class LancamentoRequestTest {

    private final Validator validator =
            Validation.buildDefaultValidatorFactory().getValidator();

    private LancamentoRequest request(BigDecimal valor, LocalDate data) {
        return new LancamentoRequest("Mercado", valor, data, TipoLancamento.DESPESA,
                UUID.randomUUID(), UUID.randomUUID());
    }

    @Test
    void requestValidoNaoTemViolacoes() {
        assertTrue(validator.validate(
                request(new BigDecimal("150.90"), LocalDate.of(2026, 10, 1))).isEmpty());
    }

    @Test
    void requestVazioViolaOsSeisCampos() {
        Set<String> campos = validator
                .validate(new LancamentoRequest(null, null, null, null, null, null)).stream()
                .map(v -> v.getPropertyPath().toString())
                .collect(Collectors.toSet());

        assertEquals(Set.of("descricao", "valor", "data", "tipo", "contaId", "categoriaId"), campos);
    }

    @Test
    void rejeitaDataNoFuturo() {
        assertEquals(1, validator.validate(
                request(new BigDecimal("10.00"), LocalDate.now().plusDays(1))).size());
    }

    @Test
    void rejeitaValorComTresCasasDecimais() {
        assertEquals(1, validator.validate(
                request(new BigDecimal("10.999"), LocalDate.of(2026, 10, 1))).size());
    }
}