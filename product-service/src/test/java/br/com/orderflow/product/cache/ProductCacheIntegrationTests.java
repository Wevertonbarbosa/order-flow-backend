package br.com.orderflow.product.cache;

import java.math.BigDecimal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.cache.CacheManager;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import br.com.orderflow.product.domain.entity.Product;
import br.com.orderflow.product.domain.repository.ProductRepository;

import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.testcontainers.containers.GenericContainer;

@Testcontainers
@SpringBootTest
@AutoConfigureMockMvc
class ProductCacheIntegrationTests {

  @Container
  private static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");

  @Container
  private static final GenericContainer<?> redis = new GenericContainer<>("redis:8")
      .withExposedPorts(6379);

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private CacheManager cacheManager;

  @MockitoSpyBean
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
  void limparEstado() {
    productRepository.deleteAllInBatch();
    clearInvocations(productRepository);
    cacheManager.getCache("products").clear();
  }

  @Test
  void deveConsultarBancoApenasNaPrimeiraBuscaPorId() throws Exception {
    Product product = salvarProduto("Café", "19.90");

    // Primeira chamada preenche o cache.
    mockMvc.perform(get("/api/products/{id}", product.getId()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.name").value("Café"));

    // Segunda chamada deve servir a entrada já armazenada.
    mockMvc.perform(get("/api/products/{id}", product.getId()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.name").value("Café"));

    verify(productRepository, times(1)).findById(product.getId());
  }

  @Test
  void deveAtualizarCacheDepoisDaAtualizacaoPersistida() throws Exception {
    Product product = salvarProduto("Nome antigo", "10.00");
    clearInvocations(productRepository);

    // Preenche o cache com os dados anteriores.
    mockMvc.perform(get("/api/products/{id}", product.getId()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.name").value("Nome antigo"));
    clearInvocations(productRepository);

    // Atualiza o banco e substitui o valor no cache.
    mockMvc.perform(put("/api/products/{id}", product.getId())
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"name\":\"Nome atualizado\",\"price\":25.50}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.name").value("Nome atualizado"))
        .andExpect(jsonPath("$.price").value(25.50));

    // A busca seguinte usa o valor atualizado sem consultar o banco.
    mockMvc.perform(get("/api/products/{id}", product.getId()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.name").value("Nome atualizado"))
        .andExpect(jsonPath("$.price").value(25.50));

    verify(productRepository, times(1)).findById(product.getId());
  }

  @Test
  void deveRemoverProdutoDoCacheDepoisDaExclusao() throws Exception {
    Product product = salvarProduto("Produto temporário", "8.00");
    clearInvocations(productRepository);

    // Preenche o cache antes da exclusão.
    mockMvc.perform(get("/api/products/{id}", product.getId()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.name").value("Produto temporário"));

    // Exclui o banco e invalida a entrada correspondente.
    mockMvc.perform(delete("/api/products/{id}", product.getId()))
        .andExpect(status().isNoContent());

    // Não encontra cache nem banco após a exclusão.
    mockMvc.perform(get("/api/products/{id}", product.getId()))
        .andExpect(status().isNotFound());

    verify(productRepository, times(3)).findById(product.getId());
  }

  private Product salvarProduto(String name, String price) {
    Product product = new Product();
    product.setName(name);
    product.setPrice(new BigDecimal(price));
    return productRepository.saveAndFlush(product);
  }
}
