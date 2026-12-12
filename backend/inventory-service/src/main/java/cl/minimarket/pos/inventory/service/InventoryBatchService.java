package cl.minimarket.pos.inventory.service;

import cl.minimarket.pos.inventory.dto.CreateBatchRequest;
import cl.minimarket.pos.inventory.dto.ExpiringBatchResponse;
import cl.minimarket.pos.inventory.exception.DuplicateProductException;
import cl.minimarket.pos.inventory.exception.ProductNotFoundException;
import cl.minimarket.pos.inventory.model.InventoryBatch;
import cl.minimarket.pos.inventory.model.Product;
import cl.minimarket.pos.inventory.repository.InventoryBatchRepository;
import cl.minimarket.pos.inventory.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class InventoryBatchService {

    private static final ZoneId CHILE_ZONE = ZoneId.of("America/Santiago");

    private final InventoryBatchRepository inventoryBatchRepository;
    private final ProductRepository productRepository;

    @Transactional(readOnly = true)
    public List<ExpiringBatchResponse> findExpiringBatches(int days) {
        if (days < 0 || days > 3650) {
            throw new IllegalArgumentException("El parámetro days debe estar entre 0 y 3650");
        }
        LocalDate today = LocalDate.now(CHILE_ZONE);
        LocalDate cutoff = today.plusDays(days);
        List<InventoryBatch> batches = inventoryBatchRepository.findExpiringWithStock(cutoff);

        Set<Long> productIds = batches.stream()
                .map(InventoryBatch::getProductId)
                .collect(Collectors.toSet());
        Map<Long, Product> productsById = productRepository.findAllById(productIds).stream()
                .collect(Collectors.toMap(Product::getId, Function.identity()));

        log.info("Consulta de lotes por vencer days={} cutoff={} resultados={}", days, cutoff, batches.size());
        return batches.stream()
                .map(b -> toResponse(b, productsById.get(b.getProductId()), today))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ExpiringBatchResponse> findByProductId(Long productId) {
        Product product = productRepository.findByIdAndIsActiveTrue(productId)
                .orElseThrow(() -> new ProductNotFoundException("Producto no encontrado con id: " + productId));
        LocalDate today = LocalDate.now(CHILE_ZONE);
        return inventoryBatchRepository.findByProductIdOrderByExpirationDateAsc(productId).stream()
                .map(b -> toResponse(b, product, today))
                .toList();
    }

    @Transactional
    public ExpiringBatchResponse createBatch(CreateBatchRequest request) {
        Product product = productRepository.findByIdAndIsActiveTrue(request.productId())
                .orElseThrow(() -> new ProductNotFoundException("Producto no encontrado con id: " + request.productId()));

        String batchNumber = request.batchNumber().trim();
        if (inventoryBatchRepository.existsByProductIdAndBatchNumber(product.getId(), batchNumber)) {
            throw new DuplicateProductException(
                    "Ya existe el lote '" + batchNumber + "' para el producto id: " + product.getId());
        }

        BigDecimal qty = request.quantity().setScale(3, RoundingMode.HALF_UP);
        BigDecimal cost = request.costPrice() != null ? request.costPrice().setScale(2, RoundingMode.HALF_UP) : product.getCostPrice();

        InventoryBatch batch = InventoryBatch.builder()
                .productId(product.getId())
                .batchNumber(batchNumber)
                .expirationDate(request.expirationDate())
                .initialQuantity(qty)
                .currentQuantity(qty)
                .costPrice(cost)
                .build();

        InventoryBatch savedBatch = inventoryBatchRepository.save(batch);

        product.setStockQuantity(product.getStockQuantity().add(qty).setScale(3, RoundingMode.HALF_UP));
        if (request.costPrice() != null && request.costPrice().compareTo(BigDecimal.ZERO) > 0) {
            product.setCostPrice(cost);
        }
        productRepository.save(product);

        log.info("Lote registrado batchId={} productId={} batchNumber={} expiration={} qty={}",
                savedBatch.getId(), product.getId(), savedBatch.getBatchNumber(), savedBatch.getExpirationDate(), qty);
        return toResponse(savedBatch, product, LocalDate.now(CHILE_ZONE));
    }

    private ExpiringBatchResponse toResponse(InventoryBatch batch, Product product, LocalDate today) {
        Long daysUntil = batch.getExpirationDate() != null
                ? ChronoUnit.DAYS.between(today, batch.getExpirationDate())
                : null;
        boolean expired = daysUntil != null && daysUntil < 0;
        return new ExpiringBatchResponse(
                batch.getId(),
                batch.getProductId(),
                product != null ? product.getSku() : null,
                product != null ? product.getName() : "Producto #" + batch.getProductId(),
                batch.getBatchNumber(),
                batch.getExpirationDate(),
                daysUntil,
                expired,
                batch.getInitialQuantity(),
                batch.getCurrentQuantity(),
                batch.getCostPrice(),
                batch.getReceivedAt()
        );
    }
}
