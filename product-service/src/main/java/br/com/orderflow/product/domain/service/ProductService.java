
package br.com.orderflow.product.domain.service;

import java.math.BigDecimal;

import org.springframework.beans.BeanUtils;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.CachePut;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import br.com.orderflow.product.api.dto.ProductRequest;
import br.com.orderflow.product.api.dto.ProductResponse;
import br.com.orderflow.product.domain.entity.Product;
import br.com.orderflow.product.domain.repository.ProductRepository;
import br.com.orderflow.product.exception.ProductNotFoundException;
import lombok.RequiredArgsConstructor;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

@Service
@RequiredArgsConstructor
public class ProductService {

  private final ProductRepository productRepository;

  // GET com paginação e busca opcional por nome.
  public Page<ProductResponse> findAll(String name, Pageable pageable) {

    // Filtro
    // Se o nome for nulo ou vazio, busca todos os produtos com paginação.
    Page<Product> products = (name == null || name.isBlank())
        ? productRepository.findAll(pageable)
        : productRepository.findByNameContainingIgnoreCase(name.trim(), pageable);

    return products.map(ProductResponse::new);
  }

  // GET por ID
  @Cacheable(cacheNames = "products", key = "#id")
  public ProductResponse findById(Long id) {
    Product product = productRepository.findById(id)
        .orElseThrow(() -> new ProductNotFoundException("Produto não encontrado."));

    return new ProductResponse(product);
  }

  // POST
  public ProductResponse create(ProductRequest request) {

    if (request == null) {
      throw new IllegalArgumentException("O produto não pode ser nulo.");
    }

    validateName(request.name());
    validatePrice(request.price());

    Product product = new Product();

    // Copia os dados do DTO para a entidade.
    BeanUtils.copyProperties(request, product);

    return new ProductResponse(productRepository.save(product));
  }

  // PUT
  @CachePut(cacheNames = "products", key = "#id")
  public ProductResponse update(Long id, ProductRequest request) {

    if (request == null) {
      throw new IllegalArgumentException("O produto não pode ser nulo.");
    }

    validateName(request.name());
    validatePrice(request.price());

    Product product = productRepository.findById(id)
        .orElseThrow(() -> new ProductNotFoundException("Produto não encontrado."));

    BeanUtils.copyProperties(request, product);

    return new ProductResponse(productRepository.save(product));
  }

  // DELETE
  @CacheEvict(cacheNames = "products", key = "#id")
  public void delete(Long id) {
    Product product = productRepository.findById(id)
        .orElseThrow(() -> new ProductNotFoundException("Produto não encontrado."));

    productRepository.delete(product);
  }

  private void validateName(String name) {
    if (name == null || name.isBlank()) {
      throw new IllegalArgumentException("O nome do produto não pode ser vazio.");
    }
  }

  private void validatePrice(BigDecimal price) {

    if (price == null || price.compareTo(BigDecimal.ZERO) <= 0) {
      throw new IllegalArgumentException(
          "O preço do produto deve ser maior que zero.");
    }

    if (price.stripTrailingZeros().scale() > 2) {
      throw new IllegalArgumentException(
          "O preço do produto não pode ter mais de duas casas decimais.");
    }
  }
}
