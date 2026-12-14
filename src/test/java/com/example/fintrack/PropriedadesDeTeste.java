package com.example.fintrack;

import java.time.Duration;

import com.example.fintrack.config.FintrackPropriedades;
import com.example.fintrack.config.FintrackPropriedades.Jwt;
import com.example.fintrack.config.FintrackPropriedades.Login;
import com.example.fintrack.config.FintrackPropriedades.Paginacao;
import com.example.fintrack.config.FintrackPropriedades.Relatorio;

/** Monta {@link FintrackPropriedades} para testes que criam os serviços sem o Spring. */
public final class PropriedadesDeTeste {

    /** Segredo FALSO, só para testes. */
    public static final String SEGREDO = "segredo-falso-so-para-testes-com-mais-de-32-bytes";
    public static final int MESES_RETROATIVOS = 24;
    public static final int MAX_FALHAS_LOGIN = 3;
    public static final Duration JANELA_LOGIN = Duration.ofMinutes(15);

    private PropriedadesDeTeste() {
    }

    /** Valores iguais aos do application.yml, com um segredo falso. */
    public static FintrackPropriedades padrao() {
        return comSegredo(SEGREDO);
    }

    public static FintrackPropriedades comSegredo(String segredo) {
        return new FintrackPropriedades(
                new Jwt(segredo, Duration.ofHours(1)),
                new Paginacao(100),
                new Relatorio(MESES_RETROATIVOS),
                new Login(MAX_FALHAS_LOGIN, JANELA_LOGIN));
    }
}
