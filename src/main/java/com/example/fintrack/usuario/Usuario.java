package com.example.fintrack.usuario;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "usuario")
public class Usuario {

    /** Usuário criado pela V7, dono das contas anteriores à autenticação. Não consegue fazer login. */
    public static final UUID ID_LEGADO = UUID.fromString("00000000-0000-0000-0000-000000000000");

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, unique = true, length = 254)
    private String email;

    /** Hash BCrypt da senha ($2a$...), nunca a senha em texto. */
    @Column(nullable = false, length = 100)
    private String senha;

    protected Usuario() {
        // exigido pelo JPA
    }

    public Usuario(String email, String senhaComHash) {
        this.email = email;
        this.senha = senhaComHash;
    }

    public UUID getId() { return id; }

    public String getEmail() { return email; }

    public String getSenha() { return senha; }
}
