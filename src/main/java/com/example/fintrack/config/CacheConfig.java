package com.example.fintrack.config;

import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Configuration;

/**
 * Liga o suporte a {@code @Cacheable}/{@code @CacheEvict}. Como o Caffeine está no classpath,
 * o Spring Boot monta um CaffeineCacheManager com os nomes e a especificação de
 * {@code spring.cache.*} no application.yml (tamanho máximo e expiração).
 */
@Configuration
@EnableCaching
public class CacheConfig {

    /** Lista de categorias (compartilhada entre todos os usuários). */
    public static final String CATEGORIAS = "categorias";
}
