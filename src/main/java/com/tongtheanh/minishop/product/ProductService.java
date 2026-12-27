package com.tongtheanh.minishop.product;

import com.tongtheanh.minishop.common.PageResponse;
import com.tongtheanh.minishop.product.dto.ProductRequest;
import com.tongtheanh.minishop.product.dto.ProductResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class ProductService {

    private final ProductRepository productRepository;
    private final ProductCache productCache;
    private final ApplicationEventPublisher events;

    public PageResponse<ProductResponse> getProducts(int page, int size) {
        return PageResponse.from(productRepository
                .findAll(PageRequest.of(page, size, Sort.by("id").descending()))
                .map(ProductResponse::from));
    }

    public ProductResponse getProduct(Long id) {
        return productCache.find(id).orElseGet(() -> {
            ProductResponse product = ProductResponse.from(findProduct(id));
            productCache.save(product);
            return product;
        });
    }

    @Transactional
    public ProductResponse create(ProductRequest request) {
        return ProductResponse.from(productRepository.save(new Product(request.name(), request.price(), 0)));
    }

    @Transactional
    public ProductResponse update(Long id, ProductRequest request) {
        Product product = findProduct(id);
        product.update(request.name(), request.price());
        events.publishEvent(new ProductChangedEvent(id));
        return ProductResponse.from(product);
    }

    @Transactional
    public ProductResponse adjustStock(Long id, int quantity) {
        boolean adjusted = productRepository.adjustStock(id, quantity) == 1;
        Product product = findProduct(id);
        if (!adjusted) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Not enough stock: only " + product.getStock() + " left");
        }
        events.publishEvent(new ProductChangedEvent(id));
        return ProductResponse.from(product);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Product takeStock(Long id, int quantity) {
        boolean taken = productRepository.takeStock(id, quantity) == 1;
        Product product = findProduct(id);
        if (!taken) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Not enough stock: " + product.getName());
        }
        events.publishEvent(new ProductChangedEvent(id));
        return product;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void addSold(Long id, int quantity) {
        productRepository.addSold(id, quantity);
        events.publishEvent(new ProductChangedEvent(id));
    }

    private Product findProduct(Long id) {
        return productRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found"));
    }
}
