package com.example.fintrack.lancamento;

import java.util.UUID;

public class LancamentoNaoEncontradoException extends RuntimeException {

    public LancamentoNaoEncontradoException(UUID id){
        super("Lancamento não encontrado: " + id);
    }
    



}
