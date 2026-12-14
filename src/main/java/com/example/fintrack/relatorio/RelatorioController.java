package com.example.fintrack.relatorio;

import java.nio.charset.StandardCharsets;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.example.fintrack.comum.UsuarioLogado;

import io.swagger.v3.oas.annotations.tags.Tag;

@Tag(name = "Relatórios", description = "Consolidados calculados no banco")
@RestController
@RequestMapping("/api/v1/relatorios")
public class RelatorioController {

    static final MediaType TEXT_CSV = new MediaType("text", "csv", StandardCharsets.UTF_8);

    private final RelatorioServico servico;

    public RelatorioController(RelatorioServico servico) {
        this.servico = servico;
    }

    @GetMapping("/mensal")
    public RelatorioMensalResponse mensal(@RequestParam int ano, @RequestParam int mes,
                                          Authentication autenticacao) {
        return servico.mensal(UsuarioLogado.id(autenticacao), ano, mes);
    }

    /** O mesmo relatório, em CSV, para abrir numa planilha. As mesmas validações de ano e mês. */
    @GetMapping("/mensal/csv")
    public ResponseEntity<String> mensalCsv(@RequestParam int ano, @RequestParam int mes,
                                            Authentication autenticacao) {
        RelatorioMensalResponse relatorio = servico.mensal(UsuarioLogado.id(autenticacao), ano, mes);
        // "attachment": o navegador baixa o arquivo com este nome em vez de mostrar o texto
        ContentDisposition arquivo = ContentDisposition.attachment()
                .filename("relatorio-%d-%02d.csv".formatted(ano, mes))
                .build();
        return ResponseEntity.ok()
                .contentType(TEXT_CSV)
                .header(HttpHeaders.CONTENT_DISPOSITION, arquivo.toString())
                .body(RelatorioCsv.gerar(relatorio));
    }
}
