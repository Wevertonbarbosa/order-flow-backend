package br.com.orderflow.product;

import java.math.BigDecimal;
import java.util.Arrays;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import br.com.orderflow.product.domain.entity.Product;
import br.com.orderflow.product.domain.repository.ProductRepository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.testcontainers.containers.GenericContainer;

@Testcontainers
@SpringBootTest
@AutoConfigureMockMvc
class ProductServiceApplicationTests {

  private static final Long ID_INEXISTENTE = Long.MAX_VALUE;

  @Container
  private static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");

  @Container
  private static final GenericContainer<?> redis = new GenericContainer<>("redis:8")
      .withExposedPorts(6379);

  @Autowired
  private Flyway flyway;

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private ProductRepository productRepository;

  @DynamicPropertySource
  static void datasourceProperties(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", postgres::getJdbcUrl);
    registry.add("spring.datasource.username", postgres::getUsername);
    registry.add("spring.datasource.password", postgres::getPassword);
    registry.add("spring.data.redis.host", redis::getHost);
    registry.add("spring.data.redis.port", redis::getFirstMappedPort);
  }

  @BeforeEach
  void limparProdutos() {
    productRepository.deleteAllInBatch();
  }

  @Test
  void deveCriarEPersistirProduto() throws Exception {
    // Cria o produto pela API e confirma a persistência.
    String response = mockMvc.perform(post("/api/products")
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"name\":\"Café especial\",\"price\":19.90}"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.id").isNumber())
        .andExpect(jsonPath("$.name").value("Café especial"))
        .andExpect(jsonPath("$.price").value(19.90))
        .andReturn()
        .getResponse()
        .getContentAsString();

    Long id = Long.valueOf(com.jayway.jsonpath.JsonPath.read(response, "$.id").toString());
    Product persisted = productRepository.findById(id).orElseThrow();
    assertEquals("Café especial", persisted.getName());
    assertEquals(new BigDecimal("19.90"), persisted.getPrice());
  }

  @Test
  void deveListarProdutosComPaginacao() throws Exception {
    salvarProduto("Produto A", "10.00");
    salvarProduto("Produto B", "20.00");
    salvarProduto("Produto C", "30.00");

    // Retorna a página pedida com os metadados corretos.
    mockMvc.perform(get("/api/products")
        .param("page", "0")
        .param("size", "2")
        .param("sort", "id,asc"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content.length()").value(2))
        .andExpect(jsonPath("$.content[0].name").value("Produto A"))
        .andExpect(jsonPath("$.content[1].name").value("Produto B"))
        .andExpect(jsonPath("$.number").value(0))
        .andExpect(jsonPath("$.size").value(2))
        .andExpect(jsonPath("$.totalElements").value(3))
        .andExpect(jsonPath("$.totalPages").value(2));
  }

  @Test
  void deveBuscarProdutoExistentePorId() throws Exception {
    Product product = salvarProduto("Café", "19.90");

    // Retorna os dados do produto persistido.
    mockMvc.perform(get("/api/products/{id}", product.getId()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(product.getId()))
        .andExpect(jsonPath("$.name").value("Café"))
        .andExpect(jsonPath("$.price").value(19.90));
  }

  @Test
  void deveFiltrarProdutosPorNome() throws Exception {
    salvarProduto("Café especial", "19.90");
    salvarProduto("Chá verde", "12.50");

    // Filtra pela parte do nome e retorna o produto correspondente.
    mockMvc.perform(get("/api/products")
        .param("name", "café")
        .param("page", "0")
        .param("size", "10"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content.length()").value(1))
        .andExpect(jsonPath("$.content[0].name").value("Café especial"))
        .andExpect(jsonPath("$.content[0].price").value(19.90))
        .andExpect(jsonPath("$.totalElements").value(1));
  }

  @Test
  void deveAtualizarEPersistirProduto() throws Exception {
    Product product = salvarProduto("Nome antigo", "5.00");

    // Atualiza pela API e confirma os novos dados no banco.
    mockMvc.perform(put("/api/products/{id}", product.getId())
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"name\":\"Nome atualizado\",\"price\":25.50}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(product.getId()))
        .andExpect(jsonPath("$.name").value("Nome atualizado"))
        .andExpect(jsonPath("$.price").value(25.50));

    Product persisted = productRepository.findById(product.getId()).orElseThrow();
    assertEquals("Nome atualizado", persisted.getName());
    assertEquals(new BigDecimal("25.50"), persisted.getPrice());
  }

  @Test
  void deveExcluirProdutoPersistido() throws Exception {
    Product product = salvarProduto("Produto para excluir", "8.00");

    // Exclui pela API e confirma a remoção no banco.
    mockMvc.perform(delete("/api/products/{id}", product.getId()))
        .andExpect(status().isNoContent())
        .andExpect(content().string(""));

    assertFalse(productRepository.existsById(product.getId()));
  }

  @Test
  void deveRetornarNaoEncontradoAoBuscarProdutoInexistente() throws Exception {
    // Retorna 404 e a mensagem para um identificador ausente.
    mockMvc.perform(get("/api/products/{id}", ID_INEXISTENTE))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.message").value("Produto não encontrado."));
  }

  @Test
  void deveRetornarNaoEncontradoAoAtualizarProdutoInexistente() throws Exception {
    // Retorna 404 sem criar produto para um identificador ausente.
    mockMvc.perform(put("/api/products/{id}", ID_INEXISTENTE)
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"name\":\"Produto\",\"price\":10.00}"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.message").value("Produto não encontrado."));

    assertEquals(0, productRepository.count());
  }

  @Test
  void deveRetornarNaoEncontradoAoExcluirProdutoInexistente() throws Exception {
    // Retorna 404 para exclusão de identificador ausente.
    mockMvc.perform(delete("/api/products/{id}", ID_INEXISTENTE))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.message").value("Produto não encontrado."));

    assertEquals(0, productRepository.count());
  }

  @Test
  void deveAplicarMigrationFlywayV1() {
    boolean migrationV1Applied = Arrays.stream(flyway.info().applied())
        .anyMatch(migration -> migration.getVersion() != null
            && "1".equals(migration.getVersion().getVersion()));

    // Confirma que a migration inicial foi aplicada no banco temporário.
    assertTrue(migrationV1Applied, "A migration V1 deveria estar aplicada.");
  }

  @Test
  void deveRetornarSaudeDaAplicacaoComoAtiva() throws Exception {
    // Confirma o estado geral da aplicação.
    mockMvc.perform(get("/actuator/health"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("UP"));
  }

  @Test
  void deveRetornarSaudeDoBancoComoAtiva() throws Exception {
    // Confirma a conexão real com o PostgreSQL temporário.
    mockMvc.perform(get("/actuator/health/db"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("UP"));
  }

  @Test
  void deveRetornarInformacoesDaAplicacao() throws Exception {
    // Confirma os metadados configurados para o Actuator.
    mockMvc.perform(get("/actuator/info"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.app.name").value("product-service"))
        .andExpect(jsonPath("$.app.description")
            .value("Microsserviço responsável pelo gerenciamento de produtos do OrderFlow."));
  }

  private Product salvarProduto(String name, String price) {
    Product product = new Product();
    product.setName(name);
    product.setPrice(new BigDecimal(price));
    return productRepository.saveAndFlush(product);
  }
}
