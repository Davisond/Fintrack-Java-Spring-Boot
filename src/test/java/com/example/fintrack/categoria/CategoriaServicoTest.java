package com.example.fintrack.categoria;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;

@ExtendWith(MockitoExtension.class)
class CategoriaServicoTest {

    @Mock
    private CategoriaRepository repositorio;

    @InjectMocks
    private CategoriaServico servico;

    @Test
    void deveListarCategoriasOrdenadasPorNome() {
        List<Categoria> categorias = List.of(
                new Categoria("Alimentação", "#FF8800"),
                new Categoria("Moradia", "#3366CC"));
        when(repositorio.findAll(Sort.by("nome"))).thenReturn(categorias);

        assertThat(servico.listar())
                .extracting(CategoriaResponse::nome)
                .containsExactly("Alimentação", "Moradia");
    }

    @Test
    void deveCriarCategoriaComNomeECor() {
        when(repositorio.save(any(Categoria.class))).thenAnswer(inv -> inv.getArgument(0));

        Categoria criada = servico.criar("Lazer", "#AA00FF");

        assertThat(criada.getNome()).isEqualTo("Lazer");
        assertThat(criada.getCor()).isEqualTo("#AA00FF");
        verify(repositorio).save(any(Categoria.class));
    }

    @Test
    void deveLancarExcecaoAoBuscarCategoriaInexistente() {
        UUID id = UUID.randomUUID();
        when(repositorio.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servico.buscar(id))
                .isInstanceOf(CategoriaNaoEncontradaException.class)
                .hasMessageContaining(id.toString());
    }

    @Test
    void deveAtualizarNomeECorDaCategoriaExistente() {
        UUID id = UUID.randomUUID();
        Categoria existente = new Categoria("Mercado", "#FF8800");
        when(repositorio.findById(id)).thenReturn(Optional.of(existente));

        Categoria atualizada = servico.atualizar(id, "Supermercado", "#00AA55");

        assertThat(atualizada.getNome()).isEqualTo("Supermercado");
        assertThat(atualizada.getCor()).isEqualTo("#00AA55");
    }

    @Test
    void deveRemoverEForcarOFlushNessaOrdem() {
        UUID id = UUID.randomUUID();
        Categoria existente = new Categoria("Mercado", "#FF8800");
        when(repositorio.findById(id)).thenReturn(Optional.of(existente));

        servico.remover(id);

        InOrder ordem = inOrder(repositorio);
        ordem.verify(repositorio).delete(existente);
        ordem.verify(repositorio).flush();
    }

    @Test
    void naoDeveRemoverQuandoACategoriaNaoExiste() {
        UUID id = UUID.randomUUID();
        when(repositorio.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servico.remover(id))
                .isInstanceOf(CategoriaNaoEncontradaException.class);

        verify(repositorio, never()).delete(any());
    }
}