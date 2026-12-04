package com.example.fintrack.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ProblemDetail;

import com.example.fintrack.categoria.CategoriaNaoEncontradaException;

class TratadorDeErrosTest {

    private final TratadorDeErros tratador = new TratadorDeErros();

    @Test
    void violacaoDeIntegridadeDevolve409SemVazarDetalhes() {
        ProblemDetail problema = tratador.conflitoDeIntegridade(
                new DataIntegrityViolationException("fk_lancamento_categoria segredo-interno"));

        assertEquals(409, problema.getStatus());
        assertFalse(String.valueOf(problema.getDetail()).contains("segredo-interno"));
    }

    @Test
    void erroInesperadoDevolve500SemVazarDetalhes() {
        ProblemDetail problema = tratador.erroInesperado(new RuntimeException("senha-do-banco"));

        assertEquals(500, problema.getStatus());
        assertFalse(String.valueOf(problema.getDetail()).contains("senha-do-banco"));
    }

    @Test
    void categoriaNaoEncontradaDevolve404() {
        ProblemDetail problema = tratador.categoriaNaoEncontrada(
                new CategoriaNaoEncontradaException(UUID.randomUUID()));

        assertEquals(404, problema.getStatus());
    }
}