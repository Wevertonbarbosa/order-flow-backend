package br.com.orderflow.product.api.controller;

import java.math.BigDecimal;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.cache.CacheManager;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import br.com.orderflow.product.api.dto.ProductRequest;
import br.com.orderflow.product.api.dto.ProductResponse;
import br.com.orderflow.product.domain.service.ProductService;
import br.com.orderflow.product.exception.ProductNotFoundException;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ProductController.class)
@Import(ProductControllerTest.CacheTestConfiguration.class)
class ProductControllerTest {

  @Autowired
  private MockMvc mockMvc;

  @MockitoBean
  private ProductService productService;

  @Test
  void deveListarProdutosComPaginacao() throws Exception {
    ProductResponse product = produto(1L, "Café", "10.00");
    when(productService.findAll(null, PageRequest.of(1, 2)))
        .thenReturn(new PageImpl<>(List.of(product), PageRequest.of(1, 2), 5));

    // Retorna os itens e metadados da página solicitada.
    mockMvc.perform(get("/api/products")
            .param("page", "1")
            .param("size", "2"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content[0].id").value(1))
        .andExpect(jsonPath("$.content[0].name").value("Café"))
        .andExpect(jsonPath("$.content[0].price").value(10.0))
        .andExpect(jsonPath("$.number").value(1))
        .andExpect(jsonPath("$.size").value(2))
        .andExpect(jsonPath("$.totalElements").value(5));

    verify(productService).findAll(null, PageRequest.of(1, 2));
  }

  @Test
  void deveListarProdutosFiltrandoPorNome() throws Exception {
    ProductResponse product = produto(2L, "Chá verde", "12.50");
    when(productService.findAll("Chá", PageRequest.of(0, 5)))
        .thenReturn(new PageImpl<>(List.of(product), PageRequest.of(0, 5), 1));

    // Encaminha filtro e paginação ao serviço.
    mockMvc.perform(get("/api/products")
            .param("name", "Chá")
            .param("page", "0")
            .param("size", "5"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content[0].id").value(2))
        .andExpect(jsonPath("$.content[0].name").value("Chá verde"))
        .andExpect(jsonPath("$.content[0].price").value(12.5));

    verify(productService).findAll("Chá", PageRequest.of(0, 5));
  }

  @Test
  void deveBuscarProdutoPorId() throws Exception {
    when(productService.findById(3L)).thenReturn(produto(3L, "Café", "19.90"));

    // Retorna os campos do produto encontrado.
    mockMvc.perform(get("/api/products/3"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(3))
        .andExpect(jsonPath("$.name").value("Café"))
        .andExpect(jsonPath("$.price").value(19.9));

    verify(productService).findById(3L);
  }

  @Test
  void deveRetornarNaoEncontradoAoBuscarIdInexistente() throws Exception {
    when(productService.findById(404L))
        .thenThrow(new ProductNotFoundException("Produto não encontrado."));

    // Converte produto inexistente em 404 com mensagem.
    mockMvc.perform(get("/api/products/404"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.message").value("Produto não encontrado."));
  }

  @Test
  void deveCriarProdutoComStatusCriado() throws Exception {
    ProductRequest request = new ProductRequest("Café", new BigDecimal("19.90"));
    when(productService.create(eq(request))).thenReturn(produto(4L, "Café", "19.90"));

    // Cria o produto e retorna sua representação.
    mockMvc.perform(post("/api/products")
            .contentType("application/json")
            .content("{\"name\":\"Café\",\"price\":19.90}"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.id").value(4))
        .andExpect(jsonPath("$.name").value("Café"))
        .andExpect(jsonPath("$.price").value(19.9));

    verify(productService).create(eq(request));
  }

  @ParameterizedTest(name = "Rejeita {0}")
  @MethodSource("dadosInvalidosParaCriacao")
  void naoDeveCriarProdutoComDadosInvalidos(String descricao, String payload) throws Exception {
    // Rejeita dados inválidos antes de chamar o serviço.
    mockMvc.perform(post("/api/products")
            .contentType("application/json")
            .content(payload))
        .andExpect(status().isBadRequest());

    verifyNoInteractions(productService);
  }

  static Stream<Arguments> dadosInvalidosParaCriacao() {
    return Stream.of(
        Arguments.of("nome em branco", "{\"name\":\"   \",\"price\":10.00}"),
        Arguments.of("nome acima de 120 caracteres",
            "{\"name\":\"" + "a".repeat(121) + "\",\"price\":10.00}"),
        Arguments.of("preço nulo", "{\"name\":\"Café\",\"price\":null}"),
        Arguments.of("preço negativo", "{\"name\":\"Café\",\"price\":-1.00}"),
        Arguments.of("mais de duas casas decimais", "{\"name\":\"Café\",\"price\":10.001}"),
        Arguments.of("mais de oito dígitos inteiros", "{\"name\":\"Café\",\"price\":100000000.00}"));
  }

  @Test
  void deveRetornarRequisicaoInvalidaQuandoServicoRejeitarCriacao() throws Exception {
    when(productService.create(any(ProductRequest.class)))
        .thenThrow(new IllegalArgumentException("Preço inválido."));

    // Converte erro de negócio em 400 com mensagem.
    mockMvc.perform(post("/api/products")
            .contentType("application/json")
            .content("{\"name\":\"Café\",\"price\":10.00}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Preço inválido."));
  }

  @Test
  void deveAtualizarProdutoComSucesso() throws Exception {
    ProductRequest request = new ProductRequest("Café atualizado", new BigDecimal("22.00"));
    when(productService.update(eq(5L), eq(request)))
        .thenReturn(produto(5L, "Café atualizado", "22.00"));

    // Atualiza o produto e retorna os dados atualizados.
    mockMvc.perform(put("/api/products/5")
            .contentType("application/json")
            .content("{\"name\":\"Café atualizado\",\"price\":22.00}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(5))
        .andExpect(jsonPath("$.name").value("Café atualizado"))
        .andExpect(jsonPath("$.price").value(22.0));

    verify(productService).update(eq(5L), eq(request));
  }

  @Test
  void deveRetornarNaoEncontradoAoAtualizarProdutoInexistente() throws Exception {
    when(productService.update(eq(404L), any(ProductRequest.class)))
        .thenThrow(new ProductNotFoundException("Produto não encontrado."));

    // Converte produto inexistente em 404 com mensagem.
    mockMvc.perform(put("/api/products/404")
            .contentType("application/json")
            .content("{\"name\":\"Café\",\"price\":10.00}"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.message").value("Produto não encontrado."));
  }

  @Test
  void naoDeveAtualizarProdutoComPrecoInvalido() throws Exception {
    // A validação do request responde 400 antes de chamar o serviço.
    mockMvc.perform(put("/api/products/6")
            .contentType("application/json")
            .content("{\"name\":\"Café\",\"price\":0}"))
        .andExpect(status().isBadRequest());

    verifyNoInteractions(productService);
  }

  @Test
  void deveRetornarRequisicaoInvalidaQuandoServicoRejeitarAtualizacao() throws Exception {
    when(productService.update(eq(7L), any(ProductRequest.class)))
        .thenThrow(new IllegalArgumentException("Dados inválidos."));

    // Converte erro de negócio em 400 com mensagem.
    mockMvc.perform(put("/api/products/7")
            .contentType("application/json")
            .content("{\"name\":\"Café\",\"price\":10.00}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Dados inválidos."));
  }

  @Test
  void deveExcluirProdutoSemConteudo() throws Exception {
    // Confirma a exclusão sem corpo de resposta.
    mockMvc.perform(delete("/api/products/8"))
        .andExpect(status().isNoContent())
        .andExpect(content().string(""));

    verify(productService).delete(8L);
  }

  @Test
  void deveRetornarNaoEncontradoAoExcluirProdutoInexistente() throws Exception {
    doThrow(new ProductNotFoundException("Produto não encontrado."))
        .when(productService).delete(404L);

    // Converte produto inexistente em 404 com mensagem.
    mockMvc.perform(delete("/api/products/404"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.message").value("Produto não encontrado."));
  }

  private ProductResponse produto(Long id, String name, String price) {
    return new ProductResponse(id, name, new BigDecimal(price));
  }

  @TestConfiguration
  static class CacheTestConfiguration {

    @Bean
    CacheManager cacheManager() {
      return new ConcurrentMapCacheManager("products");
    }
  }
}
