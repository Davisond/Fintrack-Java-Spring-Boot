package com.example.fintrack.lancamento;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.domain.Specification;

import jakarta.persistence.criteria.Predicate;

final class LancamentoSpecs {

    private LancamentoSpecs() {
    }

    /** Condição obrigatória: só lançamentos de contas do usuário. Não é um filtro opcional. */
    static Specification<Lancamento> doUsuario(UUID usuarioId) {
        return (root, query, cb) -> cb.equal(root.get("conta").get("usuario").get("id"), usuarioId);
    }

    static Specification<Lancamento> comFiltro(FiltroLancamento filtro) {
        return (root, query, cb) -> {
            List<Predicate> condicoes = new ArrayList<>();

            if (filtro.contaId() != null) {
                condicoes.add(cb.equal(root.get("conta").get("id"), filtro.contaId()));
            }
            if (filtro.categoriaId() != null) {
                condicoes.add(cb.equal(root.get("categoria").get("id"), filtro.categoriaId()));
            }
            if (filtro.tipo() != null) {
                condicoes.add(cb.equal(root.get("tipo"), filtro.tipo()));
            }
            if (filtro.de() != null) {
                condicoes.add(cb.greaterThanOrEqualTo(root.<LocalDate>get("data"), filtro.de()));
            }
            if (filtro.ate() != null) {
                condicoes.add(cb.lessThanOrEqualTo(root.<LocalDate>get("data"), filtro.ate()));
            }

            return cb.and(condicoes.toArray(Predicate[]::new));
        };
    }
}