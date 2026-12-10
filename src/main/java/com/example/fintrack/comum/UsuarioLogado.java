package com.example.fintrack.comum;

import java.util.UUID;

import org.springframework.security.core.Authentication;

/** Lê o id do usuário logado a partir da autenticação que o Spring Security monta com o JWT. */
public final class UsuarioLogado {

    private UsuarioLogado() {
    }

    /** O "sub" do token é o id do usuário; o Spring o expõe como {@code getName()}. */
    public static UUID id(Authentication autenticacao) {
        return UUID.fromString(autenticacao.getName());
    }
}
