package com.example.fintrack.auth;

/** Mesma mensagem para e-mail inexistente e senha errada: não revela quais e-mails existem. */
public class CredenciaisInvalidasException extends RuntimeException {

    public CredenciaisInvalidasException() {
        super("E-mail ou senha inválidos");
    }
}
