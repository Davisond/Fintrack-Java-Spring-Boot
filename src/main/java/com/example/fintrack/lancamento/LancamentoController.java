package com.example.fintrack.lancamento;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@Tag(name = "Lançamentos", description = "Cadastro, consulta e remoção de lançamentos")
@RestController
@RequestMapping("/api/v1/lancamentos")
public class LancamentoController {

    private final LancamentoServico servico;

    public LancamentoController(LancamentoServico servico) {
        this.servico = servico;
    }

    @GetMapping
    public List<LancamentoResponse> listar() {
        return servico.listar();
    }

    @GetMapping("/{id}")
    public LancamentoResponse buscar(@PathVariable UUID id) {
        return servico.detalhar(id);
    }

    @PostMapping
    public ResponseEntity<LancamentoResponse> criar(@Valid @RequestBody LancamentoRequest r) {
        LancamentoResponse criado = servico.criar(
                r.descricao(), r.valor(), r.data(), r.tipo(), r.contaId(), r.categoriaId());
        URI local = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(criado.id())
                .toUri();
        return ResponseEntity.created(local).body(criado);
    }

    @PutMapping("/{id}")
    public LancamentoResponse atualizar(@PathVariable UUID id,
                                        @Valid @RequestBody LancamentoRequest r) {
        return servico.atualizar(
                id, r.descricao(), r.valor(), r.data(), r.tipo(), r.contaId(), r.categoriaId());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> remover(@PathVariable UUID id) {
        servico.remover(id);
        return ResponseEntity.noContent().build();
    }
}