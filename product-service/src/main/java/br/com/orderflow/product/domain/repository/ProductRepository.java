
package br.com.orderflow.product.domain.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import br.com.orderflow.product.domain.entity.Product;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

// Fornece operações de acesso ao banco de produtos.
public interface ProductRepository extends JpaRepository<Product, Long> {

  // Método de pesquisa por nome com paginação.
  Page<Product> findByNameContainingIgnoreCase(String name, Pageable pageable);

}
