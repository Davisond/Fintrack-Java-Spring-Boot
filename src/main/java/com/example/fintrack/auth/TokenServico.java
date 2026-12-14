package com.example.fintrack.auth;

import java.time.Clock;
import java.time.Instant;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import com.example.fintrack.config.FintrackPropriedades;
import com.example.fintrack.usuario.Usuario;

@Service
public class TokenServico {

    static final String EMISSOR = "fintrack";

    private final JwtEncoder encoder;
    private final FintrackPropriedades propriedades;
    private final Clock relogio;

    public TokenServico(JwtEncoder encoder, FintrackPropriedades propriedades, Clock relogio) {
        this.encoder = encoder;
        this.propriedades = propriedades;
        this.relogio = relogio;
    }

    /** Gera um JWT assinado com HS256 cujo "sub" é o id do usuário. */
    public String gerar(Usuario usuario) {
        Instant agora = relogio.instant();
        JwtClaimsSet dados = JwtClaimsSet.builder()
                .issuer(EMISSOR)
                .subject(usuario.getId().toString())
                .claim("email", usuario.getEmail())
                .issuedAt(agora)
                .expiresAt(agora.plus(propriedades.jwt().expiracao()))
                .build();
        JwsHeader cabecalho = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(cabecalho, dados)).getTokenValue();
    }
}
