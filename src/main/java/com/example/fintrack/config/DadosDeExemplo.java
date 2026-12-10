package com.example.fintrack.config;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.springframework.stereotype.Component;

import com.example.fintrack.categoria.Categoria;
import com.example.fintrack.categoria.CategoriaServico;
import com.example.fintrack.conta.ContaResponse;
import com.example.fintrack.conta.ContaServico;
import com.example.fintrack.lancamento.LancamentoServico;
import com.example.fintrack.lancamento.TipoLancamento;
import com.example.fintrack.usuario.Usuario;

import jakarta.annotation.PostConstruct;

@Component
public class DadosDeExemplo {

    private final ContaServico contas;
    private final CategoriaServico categorias;
    private final LancamentoServico lancamentos;

    public DadosDeExemplo(ContaServico contas, CategoriaServico categorias,
                          LancamentoServico lancamentos) {
        this.contas = contas;
        this.categorias = categorias;
        this.lancamentos = lancamentos;
    }

    @PostConstruct
    void carregar() {
        if (lancamentos.temLancamentos()) {
            return;
        }
        // dados de exemplo pertencem ao usuário legado (V7): nenhum usuário real os enxerga
        ContaResponse corrente = contas.criar(Usuario.ID_LEGADO, "Conta corrente", new BigDecimal("1000.00"));
        Categoria salario = categorias.criar("Salário", "#00AA55");
        Categoria alimentacao = categorias.criar("Alimentação", "#FF8800");
        Categoria moradia = categorias.criar("Moradia", "#3366CC");

        lancamentos.criar(Usuario.ID_LEGADO, "Salário", new BigDecimal("5000.00"),
                LocalDate.of(2026, 10, 5), TipoLancamento.RECEITA, corrente.id(), salario.getId());
        lancamentos.criar(Usuario.ID_LEGADO, "Mercado", new BigDecimal("150.90"),
                LocalDate.of(2026, 10, 1), TipoLancamento.DESPESA, corrente.id(), alimentacao.getId());
        lancamentos.criar(Usuario.ID_LEGADO, "Aluguel", new BigDecimal("1200.00"),
                LocalDate.of(2026, 10, 10), TipoLancamento.DESPESA, corrente.id(), moradia.getId());
    }
}