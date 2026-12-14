package com.example.fintrack.categoria;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.cache.autoconfigure.CacheAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.cache.CacheManager;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.data.domain.Sort;

import com.example.fintrack.config.CacheConfig;

/**
 * O cache só funciona através do proxy que o Spring cria em volta do serviço, então este
 * teste sobe um contexto mínimo: o CategoriaServico real, a CacheConfig e a autoconfiguração
 * de cache do Spring Boot (que monta o Caffeine). O repositório é um mock, para contar
 * quantas vezes o "banco" foi consultado. Sem banco e sem web: roda em milissegundos.
 */
class CategoriaCacheTest {

    private final CategoriaRepository repositorio = mock(CategoriaRepository.class);

    private final ApplicationContextRunner contexto = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(CacheAutoConfiguration.class))
            .withUserConfiguration(CacheConfig.class, CategoriaServico.class)
            .withBean(CategoriaRepository.class, () -> repositorio)
            .withPropertyValues(
                    "spring.cache.cache-names=" + CacheConfig.CATEGORIAS,
                    "spring.cache.caffeine.spec=maximumSize=100,expireAfterWrite=10m");

    @Test
    void deveUsarOCaffeineComoGerenciadorDeCache() {
        contexto.run(ctx -> assertThat(ctx.getBean(CacheManager.class)).isInstanceOf(CaffeineCacheManager.class));
    }

    @Test
    void deveConsultarOBancoSoNaPrimeiraListagem() {
        when(repositorio.findAll(Sort.by("nome"))).thenReturn(List.of(new Categoria("Mercado", "#FF8800")));

        contexto.run(ctx -> {
            CategoriaServico servico = ctx.getBean(CategoriaServico.class);

            List<CategoriaResponse> primeira = servico.listar();
            List<CategoriaResponse> segunda = servico.listar();
            List<CategoriaResponse> terceira = servico.listar();

            assertThat(primeira).extracting(CategoriaResponse::nome).containsExactly("Mercado");
            assertThat(segunda).isSameAs(primeira);
            assertThat(terceira).isSameAs(primeira);
            verify(repositorio, times(1)).findAll(Sort.by("nome"));
        });
    }

    @Test
    void criarDeveEsvaziarOCacheParaAProximaListagemVerACategoriaNova() {
        when(repositorio.findAll(Sort.by("nome")))
                .thenReturn(List.of(new Categoria("Mercado", "#FF8800")))
                .thenReturn(List.of(new Categoria("Mercado", "#FF8800"), new Categoria("Saúde", "#00AA55")));
        when(repositorio.save(any(Categoria.class))).thenAnswer(inv -> inv.getArgument(0));

        contexto.run(ctx -> {
            CategoriaServico servico = ctx.getBean(CategoriaServico.class);
            servico.listar();

            servico.criar("Saúde", "#00AA55");

            assertThat(servico.listar()).extracting(CategoriaResponse::nome).containsExactly("Mercado", "Saúde");
            verify(repositorio, times(2)).findAll(Sort.by("nome"));
        });
    }

    @Test
    void atualizarERemoverTambemDevemEsvaziarOCache() {
        UUID id = UUID.randomUUID();
        when(repositorio.findAll(Sort.by("nome"))).thenReturn(List.of(new Categoria("Mercado", "#FF8800")));
        when(repositorio.findById(id)).thenReturn(Optional.of(new Categoria("Mercado", "#FF8800")));

        contexto.run(ctx -> {
            CategoriaServico servico = ctx.getBean(CategoriaServico.class);
            servico.listar();
            servico.atualizar(id, "Supermercado", "#FF8800");
            servico.listar();
            servico.remover(id);
            servico.listar();

            // 3 listagens, cada uma depois de uma escrita: 3 consultas
            verify(repositorio, times(3)).findAll(Sort.by("nome"));
        });
    }
}
