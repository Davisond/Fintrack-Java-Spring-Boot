package com.example.fintrack.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.web.config.PageableHandlerMethodArgumentResolverCustomizer;

@Configuration
public class PaginacaoConfig {

    /**
     * Ajusta o componente do Spring Data que transforma {@code ?page=&size=&sort=} em
     * {@code Pageable}: um {@code size} maior que o máximo configurado é reduzido a ele.
     * Ao declarar este bean, ele substitui o que o Spring Boot montaria a partir de
     * {@code spring.data.web.pageable.*}.
     */
    @Bean
    PageableHandlerMethodArgumentResolverCustomizer limiteDePagina(FintrackPropriedades propriedades) {
        return resolver -> resolver.setMaxPageSize(propriedades.paginacao().tamanhoMaximo());
    }
}
