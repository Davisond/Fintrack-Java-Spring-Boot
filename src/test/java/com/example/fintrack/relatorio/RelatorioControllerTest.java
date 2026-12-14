package com.example.fintrack.relatorio;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import com.example.fintrack.UsuarioLogadoNosTestesWeb;

import com.example.fintrack.comum.ParametroInvalidoException;
import com.example.fintrack.lancamento.TipoLancamento;

@WebMvcTest(RelatorioController.class)
@Import(UsuarioLogadoNosTestesWeb.class)
class RelatorioControllerTest {

    private static final String URL = "/api/v1/relatorios/mensal";
    private static final String PROBLEM_JSON = "application/problem+json";
    private static final UUID USUARIO = UsuarioLogadoNosTestesWeb.ID;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RelatorioServico servico;

    @Test
    void deveDevolverORelatorioDoMesInformado() throws Exception {
        when(servico.mensal(USUARIO, 2026, 10)).thenReturn(new RelatorioMensalResponse(
                2026, 10, new BigDecimal("5000.00"), new BigDecimal("1350.90"),
                List.of(new TotalCategoriaResponse(UUID.randomUUID(), "Moradia", "#3366CC",
                        TipoLancamento.DESPESA, new BigDecimal("1200.00")))));

        mockMvc.perform(get(URL).param("ano", "2026").param("mes", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ano").value(2026))
                .andExpect(jsonPath("$.mes").value(10))
                .andExpect(jsonPath("$.totalReceitas").value(5000.00))
                .andExpect(jsonPath("$.totalDespesas").value(1350.90))
                .andExpect(jsonPath("$.porCategoria.length()").value(1))
                .andExpect(jsonPath("$.porCategoria[0].categoria").value("Moradia"))
                .andExpect(jsonPath("$.porCategoria[0].tipo").value("DESPESA"));

        verify(servico).mensal(USUARIO, 2026, 10);
    }

    @Test
    void deveRetornar400ComTituloParametroInvalidoQuandoOMesEInvalido() throws Exception {
        when(servico.mensal(USUARIO, 2026, 13)).thenThrow(new ParametroInvalidoException("O mês deve estar entre 1 e 12"));

        mockMvc.perform(get(URL).param("ano", "2026").param("mes", "13"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Parâmetro inválido"))
                .andExpect(jsonPath("$.detail").value("O mês deve estar entre 1 e 12"));
    }

    @Test
    void deveExportarORelatorioEmCsvComoArquivoParaDownload() throws Exception {
        when(servico.mensal(USUARIO, 2026, 10)).thenReturn(new RelatorioMensalResponse(
                2026, 10, new BigDecimal("5000.00"), new BigDecimal("1200.00"),
                List.of(new TotalCategoriaResponse(UUID.randomUUID(), "Moradia", "#3366CC",
                        TipoLancamento.DESPESA, new BigDecimal("1200.00")))));

        mockMvc.perform(get(URL + "/csv").param("ano", "2026").param("mes", "10"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(header().string("Content-Disposition", containsString("relatorio-2026-10.csv")))
                .andExpect(content().string(containsString("ano,mes,tipo,categoria,total\r\n")))
                .andExpect(content().string(containsString("2026,10,DESPESA,Moradia,1200.00\r\n")));
    }

    @Test
    void erroNoCsvDeveSairNoFormatoProblemDetailsMesmoPedindoCsv() throws Exception {
        when(servico.mensal(USUARIO, 2026, 13)).thenThrow(new ParametroInvalidoException("O mês deve estar entre 1 e 12"));

        mockMvc.perform(get(URL + "/csv").param("ano", "2026").param("mes", "13").accept("text/csv"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Parâmetro inválido"));
    }

    @Test
    void deveRetornar400QuandoUmParametroObrigatorioEstaAusente() throws Exception {
        mockMvc.perform(get(URL).param("ano", "2026"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON));

        verifyNoInteractions(servico);
    }

    @Test
    void deveRetornar400QuandoOAnoNaoEUmNumero() throws Exception {
        mockMvc.perform(get(URL).param("ano", "abc").param("mes", "10"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON));

        verifyNoInteractions(servico);
    }
}