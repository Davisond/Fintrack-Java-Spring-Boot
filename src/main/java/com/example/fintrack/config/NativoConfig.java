package com.example.fintrack.config;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.UUID;

import org.springframework.aot.hint.MemberCategory;
import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.RuntimeHintsRegistrar;
import org.springframework.aot.hint.annotation.RegisterReflectionForBinding;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.ImportRuntimeHints;

import com.example.fintrack.controller.TratadorDeErros;
import com.example.fintrack.lancamento.TipoLancamento;
import com.example.fintrack.validacao.ValorMonetarioValidator;

/**
 * Dicas para o build nativo (GraalVM). No executável nativo só existe a reflexão declarada
 * durante o build. O Spring declara sozinho quase tudo; aqui entra o que faltou.
 *
 * Não tem efeito na execução normal (JVM): as dicas só são lidas pelo processamento AOT.
 */
@Configuration(proxyBeanMethods = false)
@ImportRuntimeHints(NativoConfig.Dicas.class)
// O ErroDeCampo vai dentro do ProblemDetail (propriedade "erros") e o Jackson o lê por
// reflexão; sem isto, um corpo inválido dá 500 em vez de 400 na versão nativa.
@RegisterReflectionForBinding(TratadorDeErros.ErroDeCampo.class)
public class NativoConfig {

    static class Dicas implements RuntimeHintsRegistrar {

        @Override
        public void registerHints(RuntimeHints dicas, ClassLoader classLoader) {
            // O Hibernate cria, por reflexão, arrays dos tipos básicos das entidades
            // (ex.: UUID[] ao montar o metamodelo). Sem isto, a versão nativa falha ao subir com
            // "Cannot reflectively instantiate the array class 'java.util.UUID[]'".
            Class<?>[] arrays = {
                    UUID[].class, BigDecimal[].class, LocalDate[].class, LocalDateTime[].class,
                    Instant[].class, OffsetDateTime[].class, String[].class, Long[].class,
                    Integer[].class, Boolean[].class, TipoLancamento[].class };
            for (Class<?> tipo : arrays) {
                dicas.reflection().registerType(tipo);
            }

            // O Hibernate Validator cria o validador do @ValorMonetario pelo construtor, por
            // reflexão. Sem isto, todo corpo com campo monetário (conta, lançamento) dá 500 com
            // "NoSuchMethodException: ValorMonetarioValidator.<init>()".
            dicas.reflection().registerType(ValorMonetarioValidator.class,
                    MemberCategory.INVOKE_PUBLIC_CONSTRUCTORS);
        }
    }
}
