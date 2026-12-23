package com.demo.rag.controller;

import com.demo.rag.model.Product;
import com.demo.rag.repository.ProductRepository;
import com.demo.rag.service.ProductSeedService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/products")
public class ProductController {

    private final ProductSeedService productSeedService;
    private final ProductRepository productRepository;

    public ProductController(ProductSeedService productSeedService, ProductRepository productRepository) {
        this.productSeedService = productSeedService;
        this.productRepository = productRepository;
    }

    /**
     * Carga/actualiza los 25 productos electrónicos ficticios y genera sus embeddings en pgvector.
     */
    @PostMapping("/seed")
    public ResponseEntity<SeedResponse> seed() {
        int count = productSeedService.seedCatalog();
        return ResponseEntity.ok(new SeedResponse(count));
    }

    @GetMapping
    public ResponseEntity<List<Product>> listAll() {
        return ResponseEntity.ok(productRepository.findAll());
    }

    public record SeedResponse(int productsSeeded) {
    }
}
