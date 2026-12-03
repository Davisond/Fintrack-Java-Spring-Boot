package com.example.fintrack.lancamento;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import com.example.fintrack.categoria.Categoria;
import com.example.fintrack.conta.Conta;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "lancamento")
public class Lancamento {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 120)
    private String descricao;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal valor;

    @Column(nullable = false)
    private LocalDate data;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TipoLancamento tipo;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "conta_id", nullable = false)
    private Conta conta;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "categoria_id", nullable = false)
    private Categoria categoria;

    protected Lancamento() {
        // exigido pelo JPA
    }

    public Lancamento(String descricao, BigDecimal valor, LocalDate data,
                      TipoLancamento tipo, Conta conta, Categoria categoria) {
        this.descricao = descricao;
        this.valor = valor;
        this.data = data;
        this.tipo = tipo;
        this.conta = conta;
        this.categoria = categoria;
    }

    public void atualizar(String descricao, BigDecimal valor, LocalDate data,
                          TipoLancamento tipo, Conta conta, Categoria categoria) {
        this.descricao = descricao;
        this.valor = valor;
        this.data = data;
        this.tipo = tipo;
        this.conta = conta;
        this.categoria = categoria;
    }

    public UUID getId() { return id; }

    public String getDescricao() { return descricao; }

    public BigDecimal getValor() { return valor; }

    public LocalDate getData() { return data; }

    public TipoLancamento getTipo() { return tipo; }

    public Conta getConta() { return conta; }

    public Categoria getCategoria() { return categoria; }
}