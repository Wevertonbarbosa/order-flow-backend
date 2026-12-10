
package br.com.orderflow.product.api.controller;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import br.com.orderflow.product.api.dto.ProductRequest;
import br.com.orderflow.product.api.dto.ProductResponse;

import br.com.orderflow.product.domain.service.ProductService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

@RestController
@RequestMapping("/api/products")
@RequiredArgsConstructor
public class ProductController {

  private final ProductService productService;

  // GET com paginação e busca por nome.
  @GetMapping
  public Page<ProductResponse> findAll(
      @RequestParam(required = false) String name,
      Pageable pageable) {
    return productService.findAll(name, pageable);
  }

  // GET por ID
  @GetMapping("/{id}")
  public ProductResponse findById(@PathVariable Long id) {
    return productService.findById(id);
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public ProductResponse create(@RequestBody @Valid ProductRequest request) {
    return productService.create(request);
  }

  // PUT
  @PutMapping("/{id}")
  public ProductResponse update(
      @PathVariable Long id,
      @RequestBody @Valid ProductRequest request) {
    return productService.update(id, request);
  }

  // DELETE
  @DeleteMapping("/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void delete(@PathVariable Long id) {
    productService.delete(id);
  }

}
