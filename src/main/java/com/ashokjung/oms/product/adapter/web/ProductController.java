package com.ashokjung.oms.product.adapter.web;

import com.ashokjung.oms.platform.web.CurrentActor;
import com.ashokjung.oms.platform.web.PageResponse;
import com.ashokjung.oms.product.api.ProductView;
import com.ashokjung.oms.product.application.ProductService;
import com.ashokjung.oms.shared.application.PageQuery;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/products")
@Tag(name = "Products")
class ProductController {

    record CreateRequest(
            @NotBlank @Size(max = 40) @Schema(example = "MUG-BLUE") String sku,
            @NotBlank @Size(max = 200) String name,
            @NotNull @Size(max = 2000) String description) {
    }

    record UpdateRequest(@NotBlank @Size(max = 200) String name, @NotNull @Size(max = 2000) String description) {
    }

    private final ProductService products;
    private final CurrentActor actor;

    ProductController(ProductService products, CurrentActor actor) {
        this.products = products;
        this.actor = actor;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    ProductView create(@Valid @RequestBody CreateRequest request) {
        return products.create(actor.get(), request.sku(), request.name(), request.description());
    }

    @GetMapping
    PageResponse<ProductView> list(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return PageResponse.of(products.list(new PageQuery(page, size, "name", false)), p -> p);
    }

    @GetMapping("/{sku}")
    ProductView get(@PathVariable String sku) {
        return products.get(sku);
    }

    @PutMapping("/{sku}")
    ProductView update(@PathVariable String sku, @Valid @RequestBody UpdateRequest request) {
        return products.update(actor.get(), sku, request.name(), request.description());
    }

    @PostMapping("/{sku}/withdraw")
    ProductView withdraw(@PathVariable String sku) {
        return products.withdraw(actor.get(), sku);
    }
}
