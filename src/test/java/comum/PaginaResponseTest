package com.example.fintrack.comum;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

class PaginaResponseTest {

    @Test
    void convertePaginaEmDtoComOsMetadados() {
        var pagina = new PageImpl<>(List.of(1, 2), PageRequest.of(1, 2), 5);

        PaginaResponse<String> resposta = PaginaResponse.de(pagina, n -> "n" + n);

        assertEquals(List.of("n1", "n2"), resposta.conteudo());
        assertEquals(1, resposta.pagina());
        assertEquals(2, resposta.tamanho());
        assertEquals(5, resposta.totalElementos());
        assertEquals(3, resposta.totalPaginas());
    }
}