package com.example.fintrack.auth;

import java.util.UUID;

import com.example.fintrack.usuario.Usuario;

/** O que a API devolve sobre um usuário: nunca a senha nem o hash. */
public record UsuarioResponse(UUID id, String email) {

    public static UsuarioResponse de(Usuario usuario) {
        return new UsuarioResponse(usuario.getId(), usuario.getEmail());
    }
}
