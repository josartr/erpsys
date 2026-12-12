package cl.minimarket.pos.inventory.controller;

import cl.minimarket.pos.inventory.dto.CreateProductRequest;
import cl.minimarket.pos.inventory.dto.PosProductResponse;
import cl.minimarket.pos.inventory.dto.StockDeductRequest;
import cl.minimarket.pos.inventory.dto.StockRestoreRequest;
import cl.minimarket.pos.inventory.dto.UpdateProductRequest;
import cl.minimarket.pos.inventory.dto.UpdateStockRequest;
import cl.minimarket.pos.inventory.service.ProductService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.hateoas.CollectionModel;
import org.springframework.hateoas.EntityModel;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.linkTo;
import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.methodOn;

@RestController
@RequestMapping({"/api/products", "/api/v1/products"})
@RequiredArgsConstructor
@Tag(name = "Productos e Inventario", description = "Gestión de productos, escaneo de códigos de barras/packs, PLU a granel y control de stock")
public class ProductController {

    private final ProductService productService;

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Listar todos los productos", description = "Devuelve todos los productos activos (solo ADMIN).")
    public ResponseEntity<CollectionModel<EntityModel<PosProductResponse>>> findAll() {
        List<EntityModel<PosProductResponse>> items = productService.findAll().stream()
                .map(this::toModel)
                .toList();
        return ResponseEntity.ok(CollectionModel.of(
                items,
                linkTo(methodOn(ProductController.class).findAll()).withSelfRel(),
                linkTo(methodOn(ProductController.class).findAvailable()).withRel("available"),
                linkTo(methodOn(ProductController.class).findLowStock(null)).withRel("low-stock")
        ));
    }

    @GetMapping("/available")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Productos disponibles", description = "Lista productos activos con stock mayor a cero.")
    public ResponseEntity<CollectionModel<EntityModel<PosProductResponse>>> findAvailable() {
        List<EntityModel<PosProductResponse>> items = productService.findAvailable().stream()
                .map(this::toModel)
                .toList();
        return ResponseEntity.ok(CollectionModel.of(
                items,
                linkTo(methodOn(ProductController.class).findAvailable()).withSelfRel()
        ));
    }

    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Detalle de producto", description = "Obtiene un producto activo por su identificador.")
    public ResponseEntity<EntityModel<PosProductResponse>> findById(@PathVariable Long id) {
        return ResponseEntity.ok(toModel(productService.findById(id)));
    }

    @GetMapping("/scan/{code}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Escanear código de barras o PLU", description = "Busca por código de barras (incluyendo packs con precio especial) o por código PLU a granel.")
    public ResponseEntity<EntityModel<PosProductResponse>> scanByCode(@PathVariable String code) {
        return ResponseEntity.ok(toModel(productService.scanByCode(code)));
    }

    @GetMapping("/search")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Buscar productos por nombre", description = "Búsqueda parcial insensible a mayúsculas (top 20).")
    public ResponseEntity<CollectionModel<EntityModel<PosProductResponse>>> searchByName(
            @RequestParam(name = "q", defaultValue = "") String query
    ) {
        List<EntityModel<PosProductResponse>> items = productService.searchByName(query).stream()
                .map(this::toModel)
                .toList();
        return ResponseEntity.ok(CollectionModel.of(
                items,
                linkTo(methodOn(ProductController.class).searchByName(query)).withSelfRel()
        ));
    }

    @GetMapping("/low-stock")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Productos con stock bajo", description = "Lista productos con stock menor o igual a minStock o a un umbral opcional (solo ADMIN).")
    public ResponseEntity<CollectionModel<EntityModel<PosProductResponse>>> findLowStock(
            @RequestParam(required = false) BigDecimal threshold
    ) {
        List<EntityModel<PosProductResponse>> items = productService.findLowStock(threshold).stream()
                .map(this::toModel)
                .toList();
        return ResponseEntity.ok(CollectionModel.of(
                items,
                linkTo(methodOn(ProductController.class).findLowStock(threshold)).withSelfRel(),
                linkTo(methodOn(ProductController.class).findAll()).withRel("all-products")
        ));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Crear producto", description = "Registra un nuevo producto con sus códigos de barras y packs (solo ADMIN).")
    public ResponseEntity<EntityModel<PosProductResponse>> createProduct(@Valid @RequestBody CreateProductRequest request) {
        PosProductResponse created = productService.createProduct(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(toModel(created));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Actualizar producto", description = "Actualiza datos comerciales y precios de un producto (solo ADMIN).")
    public ResponseEntity<EntityModel<PosProductResponse>> updateProduct(
            @PathVariable Long id,
            @Valid @RequestBody UpdateProductRequest request
    ) {
        return ResponseEntity.ok(toModel(productService.updateProduct(id, request)));
    }

    @PatchMapping("/{id}/stock")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Actualizar stock", description = "Actualiza la cantidad de stock disponible de un producto.")
    public ResponseEntity<EntityModel<PosProductResponse>> updateStock(
            @PathVariable Long id,
            @Valid @RequestBody UpdateStockRequest request
    ) {
        return ResponseEntity.ok(toModel(productService.updateStock(id, request.stockQuantity())));
    }

    @PostMapping("/stock/deduct")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Descontar stock por venta", description = "Descuenta stock atómicamente (con criterio FEFO por lotes) para uno o más productos vendidos (usado por sales-service).")
    public ResponseEntity<List<PosProductResponse>> deductStock(@Valid @RequestBody StockDeductRequest request) {
        return ResponseEntity.ok(productService.deductStock(request));
    }

    @PostMapping("/stock/restore")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Reponer stock por anulación", description = "Repone stock atómicamente en productos y lotes al anular una venta con Nota de Crédito 61 (solo ADMIN).")
    public ResponseEntity<List<PosProductResponse>> restoreStock(@Valid @RequestBody StockRestoreRequest request) {
        return ResponseEntity.ok(productService.restoreStock(request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Eliminar producto", description = "Desactiva lógicamente un producto del catálogo (solo ADMIN).")
    public ResponseEntity<Void> deleteProduct(@PathVariable Long id) {
        productService.deleteProduct(id);
        return ResponseEntity.noContent().build();
    }

    private EntityModel<PosProductResponse> toModel(PosProductResponse product) {
        EntityModel<PosProductResponse> model = EntityModel.of(
                product,
                linkTo(methodOn(ProductController.class).findById(product.productId())).withSelfRel(),
                linkTo(methodOn(ProductController.class).findAvailable()).withRel("available")
        );
        if (product.scannedCode() != null) {
            model.add(linkTo(methodOn(ProductController.class).scanByCode(product.scannedCode())).withRel("scan"));
        }
        return model;
    }
}
