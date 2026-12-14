package com.example.fintrack.config;

import java.time.Duration;

import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.aot.hint.annotation.RegisterReflectionForBinding;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Todas as configurações próprias da aplicação, lidas de {@code fintrack.*} no application.yml.
 * O {@code @Validated} confere as anotações na inicialização: um valor inválido impede a aplicação
 * de subir, em vez de causar erro só quando alguém usar a funcionalidade.
 */
@ConfigurationProperties(prefix = "fintrack")
@Validated
// Build nativo (GraalVM): o Hibernate Validator lê por reflexão os campos dos records aninhados
// para validar o @Min, o @Size etc., e no executável nativo só existe a reflexão declarada no
// build. Sem esta linha, a versão nativa falha ao subir (MissingReflectionRegistrationError).
@RegisterReflectionForBinding({ FintrackPropriedades.Jwt.class, FintrackPropriedades.Paginacao.class,
        FintrackPropriedades.Relatorio.class, FintrackPropriedades.Login.class })
public record FintrackPropriedades(
        @Valid @NotNull Jwt jwt,
        @Valid @NotNull Paginacao paginacao,
        @Valid @NotNull Relatorio relatorio,
        @Valid @NotNull Login login) {

    /**
     * @param segredo   chave do HS256, vinda da variável de ambiente JWT_SECRET. O HS256 pede
     *                  32 bytes; como todo caractere ocupa ao menos 1 byte em UTF-8, exigir 32
     *                  caracteres garante os 32 bytes
     * @param expiracao tempo de vida do token (ex.: 1h)
     */
    public record Jwt(
            @NotBlank @Size(min = 32, message = "precisa ter no mínimo 32 caracteres") String segredo,
            @NotNull @DurationMin(seconds = 1, message = "precisa ser positiva") Duration expiracao) {
    }

    /** @param tamanhoMaximo maior {@code size} aceito numa página; acima disso, é reduzido a ele */
    public record Paginacao(@Min(1) int tamanhoMaximo) {
    }

    /** @param mesesRetroativosMaximos até quantos meses antes do mês atual o relatório mensal aceita */
    public record Relatorio(@Min(1) int mesesRetroativosMaximos) {
    }

    /**
     * Limite de tentativas de login com falha, por IP.
     *
     * @param maxFalhas quantas falhas seguidas são aceitas dentro da janela; a seguinte é recusada (429)
     * @param janela    duração da janela, contada a partir da primeira falha
     */
    public record Login(
            @Min(1) int maxFalhas,
            @NotNull @DurationMin(seconds = 1, message = "precisa ser positiva") Duration janela) {
    }
}
