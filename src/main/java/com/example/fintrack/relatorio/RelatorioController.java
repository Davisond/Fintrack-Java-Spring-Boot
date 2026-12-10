package com.example.fintrack.relatorio;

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

    private final RelatorioServico servico;

    public RelatorioController(RelatorioServico servico) {
        this.servico = servico;
    }

    @GetMapping("/mensal")
    public RelatorioMensalResponse mensal(@RequestParam int ano, @RequestParam int mes,
                                          Authentication autenticacao) {
        return servico.mensal(UsuarioLogado.id(autenticacao), ano, mes);
    }
}
