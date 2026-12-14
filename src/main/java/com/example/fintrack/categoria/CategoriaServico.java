package com.example.fintrack.categoria;

import java.util.List;
import java.util.UUID;

import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.fintrack.config.CacheConfig;

@Service
@Transactional(readOnly = true)
public class CategoriaServico {

    private final CategoriaRepository repositorio;

    public CategoriaServico(CategoriaRepository repositorio) {
        this.repositorio = repositorio;
    }

    /**
     * A primeira chamada consulta o banco e guarda o resultado no cache; as seguintes devolvem
     * a lista guardada, sem consulta. O cache guarda DTOs (records imutáveis), e não entidades
     * JPA, que ficariam desligadas da sessão e poderiam ser alteradas por quem as recebesse.
     * As categorias são as mesmas para todos os usuários, então uma única entrada basta.
     */
    @Cacheable(CacheConfig.CATEGORIAS)
    public List<CategoriaResponse> listar() {
        return repositorio.findAll(Sort.by("nome")).stream()
                .map(CategoriaResponse::de)
                .toList();
    }

    public Categoria buscar(UUID id) {
        return repositorio.findById(id)
                .orElseThrow(() -> new CategoriaNaoEncontradaException(id));
    }

    // toda escrita esvazia o cache: a próxima listagem relê do banco

    @Transactional
    @CacheEvict(cacheNames = CacheConfig.CATEGORIAS, allEntries = true)
    public Categoria criar(String nome, String cor) {
        return repositorio.save(new Categoria(nome, cor));
    }

    @Transactional
    @CacheEvict(cacheNames = CacheConfig.CATEGORIAS, allEntries = true)
    public Categoria atualizar(UUID id, String nome, String cor) {
        Categoria categoria = buscar(id);
        categoria.atualizar(nome, cor);
        return categoria;
    }

    @Transactional
    @CacheEvict(cacheNames = CacheConfig.CATEGORIAS, allEntries = true)
    public void remover(UUID id) {
        repositorio.delete(buscar(id));
        repositorio.flush();
    }
}
