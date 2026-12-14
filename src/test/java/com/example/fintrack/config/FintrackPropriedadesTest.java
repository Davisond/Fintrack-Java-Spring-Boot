package com.example.fintrack.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.context.properties.bind.validation.BindValidationException;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

/**
 * O ApplicationContextRunner sobe um contexto Spring mínimo, só com a configuração tipada,
 * em milissegundos e sem banco. Serve para provar que um valor inválido impede a subida.
 */
class FintrackPropriedadesTest {

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(FintrackPropriedades.class)
    static class SoAsPropriedades {
    }

    private final ApplicationContextRunner contexto = new ApplicationContextRunner()
            .withUserConfiguration(SoAsPropriedades.class)
            .withPropertyValues(
                    "fintrack.jwt.segredo=segredo-falso-so-para-testes-com-mais-de-32-bytes",
                    "fintrack.jwt.expiracao=1h",
                    "fintrack.paginacao.tamanho-maximo=100",
                    "fintrack.relatorio.meses-retroativos-maximos=60",
                    "fintrack.login.max-falhas=5",
                    "fintrack.login.janela=15m");

    @Test
    void deveLerOsValoresValidosDoArquivoDeConfiguracao() {
        contexto.run(ctx -> {
            assertThat(ctx).hasNotFailed();
            FintrackPropriedades propriedades = ctx.getBean(FintrackPropriedades.class);
            assertThat(propriedades.jwt().expiracao()).isEqualTo(Duration.ofHours(1));
            assertThat(propriedades.paginacao().tamanhoMaximo()).isEqualTo(100);
            assertThat(propriedades.relatorio().mesesRetroativosMaximos()).isEqualTo(60);
            assertThat(propriedades.login().maxFalhas()).isEqualTo(5);
            assertThat(propriedades.login().janela()).isEqualTo(Duration.ofMinutes(15));
        });
    }

    @ParameterizedTest(name = "{0}={1} impede a subida")
    @CsvSource({
            "fintrack.paginacao.tamanho-maximo,           -1,    paginacao.tamanhoMaximo",
            "fintrack.paginacao.tamanho-maximo,           0,     paginacao.tamanhoMaximo",
            "fintrack.relatorio.meses-retroativos-maximos, -3,   relatorio.mesesRetroativosMaximos",
            "fintrack.jwt.expiracao,                      -1h,   jwt.expiracao",
            "fintrack.jwt.segredo,                        curto, jwt.segredo",
            "fintrack.login.max-falhas,                   0,     login.maxFalhas",
            "fintrack.login.janela,                       0s,    login.janela"
    })
    void naoDeveSubirComValorInvalido(String propriedade, String valor, String campo) {
        contexto.withPropertyValues(propriedade + "=" + valor).run(ctx -> {
            assertThat(ctx).hasFailed();
            assertThat(ctx.getStartupFailure())
                    .rootCause()
                    .isInstanceOf(BindValidationException.class)
                    .hasMessageContaining(campo);
        });
    }

    @Test
    void naoDeveSubirSemOSegredoDoJwt() {
        new ApplicationContextRunner()
                .withUserConfiguration(SoAsPropriedades.class)
                .withPropertyValues(
                        "fintrack.jwt.expiracao=1h",
                        "fintrack.paginacao.tamanho-maximo=100",
                        "fintrack.relatorio.meses-retroativos-maximos=60",
                        "fintrack.login.max-falhas=5",
                        "fintrack.login.janela=15m")
                .run(ctx -> assertThat(ctx).hasFailed());
    }
}
