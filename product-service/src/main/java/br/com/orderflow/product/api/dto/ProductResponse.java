
package br.com.orderflow.product.api.dto;

import java.math.BigDecimal;

import br.com.orderflow.product.domain.entity.Product;

public record ProductResponse(
        Long id,
        String name,
        BigDecimal price) {

    public ProductResponse(Product product) {
        this(
                product.getId(),
                product.getName(),
                product.getPrice());
    }

}
