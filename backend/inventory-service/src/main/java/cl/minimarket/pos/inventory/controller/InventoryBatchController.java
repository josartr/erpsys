package cl.minimarket.pos.inventory.controller;

import cl.minimarket.pos.inventory.dto.CreateBatchRequest;
import cl.minimarket.pos.inventory.dto.ExpiringBatchResponse;
import cl.minimarket.pos.inventory.service.InventoryBatchService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/inventory/batches")
@RequiredArgsConstructor
@Tag(name = "Lotes y Vencimientos (FEFO)", description = "Control de lotes, alertas de vencimiento próximo y gestión de stock FEFO")
public class InventoryBatchController {

    private final InventoryBatchService inventoryBatchService;

    @GetMapping("/expiring")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Lotes próximos a vencer", description = "Devuelve lotes con stock disponible que vencen dentro de los próximos N días o ya vencidos (solo ADMIN).")
    public ResponseEntity<List<ExpiringBatchResponse>> findExpiringBatches(
            @RequestParam(defaultValue = "30") int days
    ) {
        return ResponseEntity.ok(inventoryBatchService.findExpiringBatches(days));
    }

    @GetMapping("/product/{productId}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Lotes por producto", description = "Lista todos los lotes registrados de un producto ordenados por fecha de vencimiento (FEFO).")
    public ResponseEntity<List<ExpiringBatchResponse>> findByProduct(@PathVariable Long productId) {
        return ResponseEntity.ok(inventoryBatchService.findByProductId(productId));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Registrar lote de inventario", description = "Registra un nuevo lote con fecha de vencimiento y suma su cantidad al stock del producto (solo ADMIN).")
    public ResponseEntity<ExpiringBatchResponse> createBatch(@Valid @RequestBody CreateBatchRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(inventoryBatchService.createBatch(request));
    }
}
