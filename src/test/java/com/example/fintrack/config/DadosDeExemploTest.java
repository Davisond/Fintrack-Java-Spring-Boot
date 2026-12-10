package com.example.fintrack.config;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.example.fintrack.categoria.Categoria;
import com.example.fintrack.categoria.CategoriaServico;
import com.example.fintrack.conta.ContaResponse;
import com.example.fintrack.conta.ContaServico;
import com.example.fintrack.lancamento.LancamentoServico;
import com.example.fintrack.usuario.Usuario;

@ExtendWith(MockitoExtension.class)
class DadosDeExemploTest {

    @Mock
    private ContaServico contas;

    @Mock
    private CategoriaServico categorias;

    @Mock
    private LancamentoServico lancamentos;

    @InjectMocks
    private DadosDeExemplo dadosDeExemplo;

    @Test
    void deveCriarDadosDeExemploQuandoNaoHaLancamentos() {
        when(lancamentos.temLancamentos()).thenReturn(false);
        when(contas.criar(any(), anyString(), any())).thenReturn(
                new ContaResponse(UUID.randomUUID(), "Conta corrente",
                        new BigDecimal("1000.00"), new BigDecimal("1000.00")));
        when(categorias.criar(anyString(), anyString()))
                .thenAnswer(chamada -> new Categoria(chamada.getArgument(0), chamada.getArgument(1)));

        dadosDeExemplo.carregar();

        verify(contas).criar(eq(Usuario.ID_LEGADO), eq("Conta corrente"), any());
        verify(categorias, times(3)).criar(anyString(), anyString());
        verify(lancamentos, times(3)).criar(eq(Usuario.ID_LEGADO), any(), any(), any(), any(), any(), any());
    }

    @Test
    void naoDeveDuplicarDadosQuandoJaExistemLancamentos() {
        when(lancamentos.temLancamentos()).thenReturn(true);

        dadosDeExemplo.carregar();

        verifyNoInteractions(contas, categorias);
        verify(lancamentos, never()).criar(any(), any(), any(), any(), any(), any(), any());
    }
}
