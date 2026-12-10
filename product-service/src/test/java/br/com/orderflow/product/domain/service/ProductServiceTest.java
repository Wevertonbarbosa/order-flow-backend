package br.com.orderflow.product.domain.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import br.com.orderflow.product.api.dto.ProductRequest;
import br.com.orderflow.product.api.dto.ProductResponse;
import br.com.orderflow.product.domain.entity.Product;
import br.com.orderflow.product.domain.repository.ProductRepository;
import br.com.orderflow.product.exception.ProductNotFoundException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProductServiceTest {

  @Mock
  private ProductRepository productRepository;

  @InjectMocks
  private ProductService productService;

  @ParameterizedTest
  @MethodSource("nomesDeBuscaVazios")
  void deveListarProdutosPaginadosSemFiltroQuandoNomeAusenteOuEmBranco(String name) {
    Pageable pageable = PageRequest.of(1, 2);
    Product product = criarProduto(1L, "Café", new BigDecimal("10.00"));
    Page<Product> products = new PageImpl<>(List.of(product), pageable, 5);
    when(productRepository.findAll(pageable)).thenReturn(products);

    // Usa a busca geral e preserva os dados da paginação.
    Page<ProductResponse> response = productService.findAll(name, pageable);

    verify(productRepository).findAll(pageable);
    assertEquals(1, response.getContent().size());
    assertEquals(1L, response.getContent().get(0).id());
    assertEquals("Café", response.getContent().get(0).name());
    assertEquals(new BigDecimal("10.00"), response.getContent().get(0).price());
    assertEquals(1, response.getNumber());
    assertEquals(2, response.getSize());
    assertEquals(5, response.getTotalElements());
  }

  static Stream<String> nomesDeBuscaVazios() {
    return Stream.of(null, "", "   ");
  }

  @Test
  void deveListarProdutosFiltrandoPorNomeSemDiferenciarMaiusculas() {
    Pageable pageable = PageRequest.of(0, 10);
    Product product = criarProduto(2L, "Café especial", new BigDecimal("15.00"));
    Page<Product> products = new PageImpl<>(List.of(product), pageable, 1);
    when(productRepository.findByNameContainingIgnoreCase("Cafe", pageable))
        .thenReturn(products);

    // Remove espaços do filtro e mapeia o resultado.
    Page<ProductResponse> response = productService.findAll("  Cafe  ", pageable);

    verify(productRepository).findByNameContainingIgnoreCase("Cafe", pageable);
    assertEquals(1, response.getTotalElements());
    assertEquals(2L, response.getContent().get(0).id());
    assertEquals("Café especial", response.getContent().get(0).name());
  }

  @Test
  void deveBuscarProdutoPorId() {
    Product product = criarProduto(3L, "Chá", new BigDecimal("8.50"));
    when(productRepository.findById(3L)).thenReturn(Optional.of(product));

    // Converte o produto encontrado para resposta.
    ProductResponse response = productService.findById(3L);

    verify(productRepository).findById(3L);
    assertEquals(3L, response.id());
    assertEquals("Chá", response.name());
    assertEquals(new BigDecimal("8.50"), response.price());
  }

  @Test
  void naoDeveBuscarProdutoInexistentePorId() {
    when(productRepository.findById(99L)).thenReturn(Optional.empty());

    // Informa que o produto não existe.
    assertThrows(ProductNotFoundException.class, () -> productService.findById(99L));

    verify(productRepository).findById(99L);
  }

  @Test
  void deveCriarProdutoEDevolverRespostaComDadosPersistidos() {
    ProductRequest request = new ProductRequest(
        "Café especial em grãos", new BigDecimal("19.9000"));
    when(productRepository.save(any(Product.class))).thenAnswer(invocation -> {
      Product product = invocation.getArgument(0);
      product.setId(42L);
      return product;
    });

    // Confirma o mapeamento do DTO, o salvamento e a resposta.
    ProductResponse response = productService.create(request);

    ArgumentCaptor<Product> productCaptor = ArgumentCaptor.forClass(Product.class);
    verify(productRepository).save(productCaptor.capture());
    Product savedProduct = productCaptor.getValue();
    assertEquals("Café especial em grãos", savedProduct.getName());
    assertEquals(new BigDecimal("19.9000"), savedProduct.getPrice());
    assertEquals(42L, response.id());
    assertEquals(savedProduct.getName(), response.name());
    assertEquals(savedProduct.getPrice(), response.price());
  }

  @Test
  void naoDeveCriarProdutoNulo() {
    // Rejeita a entrada antes de acessar o repositório.
    assertThrows(IllegalArgumentException.class, () -> productService.create(null));

    verifyNoInteractions(productRepository);
  }

  @ParameterizedTest
  @MethodSource("nomesInvalidos")
  void naoDeveAceitarNomeNuloOuEmBranco(String name) {
    ProductRequest request = new ProductRequest(name, new BigDecimal("10.00"));

    // Nomes ausentes ou compostos apenas por espaços são inválidos.
    assertThrows(IllegalArgumentException.class, () -> productService.create(request));

    verifyNoInteractions(productRepository);
  }

  static Stream<String> nomesInvalidos() {
    return Stream.of(null, "", "   ");
  }

  private Product criarProduto(Long id, String name, BigDecimal price) {
    Product product = new Product();
    product.setId(id);
    product.setName(name);
    product.setPrice(price);
    return product;
  }

  @ParameterizedTest
  @MethodSource("precosInvalidos")
  void naoDeveAceitarPrecoNuloOuNaoPositivo(BigDecimal price) {
    ProductRequest request = new ProductRequest("Produto válido", price);

    // Preços nulos ou não positivos não chegam ao repositório.
    assertThrows(IllegalArgumentException.class, () -> productService.create(request));

    verifyNoInteractions(productRepository);
  }

  static Stream<BigDecimal> precosInvalidos() {
    return Stream.of(null, BigDecimal.ZERO, new BigDecimal("-10.00"));
  }

  @Test
  void deveAtualizarProdutoExistenteEManterSeuId() {
    Product product = criarProduto(4L, "Nome antigo", new BigDecimal("5.00"));
    ProductRequest request = new ProductRequest("Nome atualizado", new BigDecimal("12.50"));
    when(productRepository.findById(4L)).thenReturn(Optional.of(product));
    when(productRepository.save(any(Product.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));

    // Atualiza os dados, salva e mantém o identificador original.
    ProductResponse response = productService.update(4L, request);

    ArgumentCaptor<Product> productCaptor = ArgumentCaptor.forClass(Product.class);
    verify(productRepository).save(productCaptor.capture());
    Product savedProduct = productCaptor.getValue();
    assertEquals(4L, savedProduct.getId());
    assertEquals("Nome atualizado", savedProduct.getName());
    assertEquals(new BigDecimal("12.50"), savedProduct.getPrice());
    assertEquals(4L, response.id());
    assertEquals("Nome atualizado", response.name());
    assertEquals(new BigDecimal("12.50"), response.price());
  }

  @Test
  void naoDeveAtualizarProdutoInexistente() {
    when(productRepository.findById(99L)).thenReturn(Optional.empty());
    ProductRequest request = new ProductRequest("Produto válido", new BigDecimal("10.00"));

    // Não salva quando o produto não é encontrado.
    assertThrows(ProductNotFoundException.class, () -> productService.update(99L, request));

    verify(productRepository).findById(99L);
    verify(productRepository, never()).save(any(Product.class));
  }

  @Test
  void naoDeveAtualizarComRequestNulo() {
    // Rejeita a entrada antes de consultar o repositório.
    assertThrows(IllegalArgumentException.class, () -> productService.update(1L, null));

    verifyNoInteractions(productRepository);
  }

  @Test
  void naoDeveAtualizarComNomeInvalido() {
    ProductRequest request = new ProductRequest("   ", new BigDecimal("10.00"));

    // Valida os dados antes de consultar o produto.
    assertThrows(IllegalArgumentException.class, () -> productService.update(1L, request));

    verifyNoInteractions(productRepository);
  }

  @Test
  void deveExcluirProdutoExistente() {
    Product product = criarProduto(5L, "Produto para excluir", new BigDecimal("3.00"));
    when(productRepository.findById(5L)).thenReturn(Optional.of(product));

    // Remove a entidade encontrada pelo identificador.
    productService.delete(5L);

    verify(productRepository).findById(5L);
    verify(productRepository).delete(product);
  }

  @Test
  void naoDeveExcluirProdutoInexistente() {
    when(productRepository.findById(99L)).thenReturn(Optional.empty());

    // Não remove quando o produto não é encontrado.
    assertThrows(ProductNotFoundException.class, () -> productService.delete(99L));

    verify(productRepository).findById(99L);
    verify(productRepository, never()).delete(any(Product.class));
  }

  @Test
  void naoDeveAceitarPrecoComMaisDeDuasCasasDecimaisSignificativas() {
    ProductRequest request = new ProductRequest(
        "Produto válido", new BigDecimal("10.001"));

    // Rejeita precisão excedente antes de salvar.
    assertThrows(IllegalArgumentException.class, () -> productService.create(request));

    verifyNoInteractions(productRepository);
  }
}
