package cl.minimarket.pos.inventory.service;

import cl.minimarket.pos.inventory.dto.CreateBarcodeRequest;
import cl.minimarket.pos.inventory.dto.CreateProductRequest;
import cl.minimarket.pos.inventory.dto.PosProductResponse;
import cl.minimarket.pos.inventory.dto.StockDeductRequest;
import cl.minimarket.pos.inventory.dto.StockRestoreRequest;
import cl.minimarket.pos.inventory.dto.UpdateProductRequest;
import cl.minimarket.pos.inventory.exception.DuplicateProductException;
import cl.minimarket.pos.inventory.exception.ProductNotFoundException;
import cl.minimarket.pos.inventory.model.InventoryBatch;
import cl.minimarket.pos.inventory.model.Product;
import cl.minimarket.pos.inventory.model.ProductBarcode;
import cl.minimarket.pos.inventory.model.UnitType;
import cl.minimarket.pos.inventory.repository.InventoryBatchRepository;
import cl.minimarket.pos.inventory.repository.ProductBarcodeRepository;
import cl.minimarket.pos.inventory.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class ProductService {

    private final ProductRepository productRepository;
    private final ProductBarcodeRepository productBarcodeRepository;
    private final InventoryBatchRepository inventoryBatchRepository;

    @Transactional(readOnly = true)
    public List<PosProductResponse> findAll() {
        return productRepository.findAllByIsActiveTrueOrderByNameAsc().stream()
                .map(this::toDefaultProductResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<PosProductResponse> findAvailable() {
        return productRepository.findByIsActiveTrueAndStockQuantityGreaterThanOrderByNameAsc(BigDecimal.ZERO).stream()
                .map(this::toDefaultProductResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public PosProductResponse findById(Long id) {
        Product product = productRepository.findByIdAndIsActiveTrue(id)
                .orElseThrow(() -> new ProductNotFoundException("Producto no encontrado con id: " + id));
        return toDefaultProductResponse(product);
    }

    @Transactional(readOnly = true)
    public List<PosProductResponse> findLowStock(BigDecimal threshold) {
        List<Product> products = (threshold != null)
                ? productRepository.findByStockAtMost(threshold)
                : productRepository.findLowStockProducts();
        log.info("Consulta de productos con stock bajo threshold={} resultados={}", threshold, products.size());
        return products.stream()
                .map(this::toDefaultProductResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public PosProductResponse scanByCode(String rawCode) {
        String code = normalize(rawCode);
        if (code == null) {
            throw new IllegalArgumentException("El código escaneado no puede estar vacío");
        }

        PosProductResponse response = productBarcodeRepository.findActiveByBarcodeWithProduct(code)
                .map(this::toBarcodeResponse)
                .orElseGet(() -> productRepository.findByPluCodeAndIsActiveTrue(code)
                        .map(product -> toProductResponse(product, product.getPluCode()))
                        .orElseThrow(() -> new ProductNotFoundException(
                                "Producto no encontrado para el código o PLU: " + code)));

        log.info("Escaneo POS exitoso code={} productId={} finalPrice={}", code, response.productId(), response.finalPrice());
        return response;
    }

    @Transactional(readOnly = true)
    public List<PosProductResponse> searchByName(String query) {
        String normalized = normalize(query);
        if (normalized == null) {
            return List.of();
        }
        return productRepository.findTop20ByNameContainingIgnoreCaseAndIsActiveTrueOrderByNameAsc(normalized)
                .stream()
                .map(this::toDefaultProductResponse)
                .toList();
    }

    @Transactional
    public PosProductResponse createProduct(CreateProductRequest request) {
        String sku = normalize(request.sku());
        String pluCode = normalize(request.pluCode());

        if (sku != null && productRepository.existsBySku(sku)) {
            throw new DuplicateProductException("Ya existe un producto con el SKU: " + sku);
        }
        if (pluCode != null && productRepository.existsByPluCode(pluCode)) {
            throw new DuplicateProductException("Ya existe un producto con el código PLU: " + pluCode);
        }

        Product product = new Product();
        product.setCategoryId(request.categoryId());
        product.setSku(sku);
        product.setPluCode(pluCode);
        product.setName(request.name().trim());
        product.setDescription(normalize(request.description()));
        product.setUnitType(request.unitType());
        product.setCostPrice(request.costPrice() != null ? request.costPrice() : BigDecimal.ZERO);
        product.setSalePrice(request.salePrice());
        product.setStockQuantity(request.stockQuantity() != null ? request.stockQuantity() : BigDecimal.ZERO);
        product.setMinStock(request.minStock() != null ? request.minStock() : BigDecimal.ZERO);
        product.setIsActive(Boolean.TRUE);

        attachBarcodes(product, request.barcodes());

        Product saved = productRepository.save(product);
        String defaultCode = saved.getBarcodes().isEmpty()
                ? (saved.getPluCode() != null ? saved.getPluCode() : saved.getSku())
                : saved.getBarcodes().getFirst().getBarcode();
        log.info("Producto creado id={} sku={} name={}", saved.getId(), saved.getSku(), saved.getName());
        return toProductResponse(saved, defaultCode);
    }

    @Transactional
    public PosProductResponse updateProduct(Long id, UpdateProductRequest request) {
        Product product = productRepository.findByIdAndIsActiveTrue(id)
                .orElseThrow(() -> new ProductNotFoundException("Producto no encontrado con id: " + id));

        product.setCategoryId(request.categoryId());
        product.setName(request.name().trim());
        product.setDescription(normalize(request.description()));
        product.setUnitType(request.unitType());
        if (request.costPrice() != null) {
            product.setCostPrice(request.costPrice());
        }
        product.setSalePrice(request.salePrice());
        if (request.minStock() != null) {
            product.setMinStock(request.minStock());
        }

        Product saved = productRepository.save(product);
        log.info("Producto actualizado id={} name={} salePrice={}", saved.getId(), saved.getName(), saved.getSalePrice());
        return toDefaultProductResponse(saved);
    }

    @Transactional
    public PosProductResponse updateStock(Long id, BigDecimal stockQuantity) {
        if (stockQuantity == null || stockQuantity.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("El stock no puede ser negativo");
        }
        Product product = productRepository.findByIdAndIsActiveTrue(id)
                .orElseThrow(() -> new ProductNotFoundException("Producto no encontrado con id: " + id));
        product.setStockQuantity(stockQuantity);
        Product saved = productRepository.save(product);
        log.info("Stock actualizado productId={} stockQuantity={}", saved.getId(), saved.getStockQuantity());
        return toDefaultProductResponse(saved);
    }

    @Transactional
    public List<PosProductResponse> deductStock(StockDeductRequest request) {
        return request.items().stream().map(item -> {
            Product product = productRepository.findByIdAndIsActiveTrue(item.productId())
                    .orElseThrow(() -> new ProductNotFoundException("Producto no encontrado con id: " + item.productId()));
            BigDecimal factor = item.conversionFactor() != null ? item.conversionFactor() : BigDecimal.ONE;
            BigDecimal unitsToDeduct = item.quantity().multiply(factor).setScale(3, RoundingMode.HALF_UP);
            BigDecimal remaining = product.getStockQuantity().subtract(unitsToDeduct);
            if (remaining.compareTo(BigDecimal.ZERO) < 0) {
                throw new IllegalArgumentException(
                        "Stock insuficiente para producto '" + product.getName()
                                + "' (disponible=" + product.getStockQuantity() + ", requerido=" + unitsToDeduct + ")");
            }
            product.setStockQuantity(remaining);
            Product saved = productRepository.save(product);

            BigDecimal deductedFromBatches = deductBatchesFefo(saved.getId(), unitsToDeduct);
            log.info("Stock descontado por venta (FEFO) productId={} deducted={} deductedFromBatches={} remaining={}",
                    saved.getId(), unitsToDeduct, deductedFromBatches, saved.getStockQuantity());
            return toDefaultProductResponse(saved);
        }).toList();
    }

    @Transactional
    public List<PosProductResponse> restoreStock(StockRestoreRequest request) {
        return request.items().stream().map(item -> {
            Product product = productRepository.findById(item.productId())
                    .orElseThrow(() -> new ProductNotFoundException("Producto no encontrado con id: " + item.productId()));
            BigDecimal factor = item.conversionFactor() != null ? item.conversionFactor() : BigDecimal.ONE;
            BigDecimal unitsToRestore = item.quantity().multiply(factor).setScale(3, RoundingMode.HALF_UP);
            product.setStockQuantity(product.getStockQuantity().add(unitsToRestore).setScale(3, RoundingMode.HALF_UP));
            Product saved = productRepository.save(product);

            BigDecimal restoredToBatches = restoreBatches(saved.getId(), unitsToRestore);
            log.info("Stock repuesto por anulación productId={} restored={} restoredToBatches={} currentStock={}",
                    saved.getId(), unitsToRestore, restoredToBatches, saved.getStockQuantity());
            return toDefaultProductResponse(saved);
        }).toList();
    }

    private BigDecimal deductBatchesFefo(Long productId, BigDecimal unitsToDeduct) {
        List<InventoryBatch> batches = inventoryBatchRepository.findAvailableForFefo(productId);
        BigDecimal pending = unitsToDeduct;
        BigDecimal totalDeducted = BigDecimal.ZERO;

        for (InventoryBatch batch : batches) {
            if (pending.compareTo(BigDecimal.ZERO) <= 0) {
                break;
            }
            BigDecimal available = batch.getCurrentQuantity();
            if (available == null || available.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            BigDecimal take = available.min(pending).setScale(3, RoundingMode.HALF_UP);
            batch.setCurrentQuantity(available.subtract(take).setScale(3, RoundingMode.HALF_UP));
            inventoryBatchRepository.save(batch);
            pending = pending.subtract(take);
            totalDeducted = totalDeducted.add(take);
        }
        return totalDeducted.setScale(3, RoundingMode.HALF_UP);
    }

    private BigDecimal restoreBatches(Long productId, BigDecimal unitsToRestore) {
        List<InventoryBatch> depletedBatches = inventoryBatchRepository.findDepletedForRestore(productId);
        BigDecimal pending = unitsToRestore;
        BigDecimal totalRestored = BigDecimal.ZERO;

        for (InventoryBatch batch : depletedBatches) {
            if (pending.compareTo(BigDecimal.ZERO) <= 0) {
                break;
            }
            BigDecimal room = batch.getInitialQuantity().subtract(batch.getCurrentQuantity());
            if (room.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            BigDecimal putBack = room.min(pending).setScale(3, RoundingMode.HALF_UP);
            batch.setCurrentQuantity(batch.getCurrentQuantity().add(putBack).setScale(3, RoundingMode.HALF_UP));
            inventoryBatchRepository.save(batch);
            pending = pending.subtract(putBack);
            totalRestored = totalRestored.add(putBack);
        }
        return totalRestored.setScale(3, RoundingMode.HALF_UP);
    }

    @Transactional
    public void deleteProduct(Long id) {
        Product product = productRepository.findByIdAndIsActiveTrue(id)
                .orElseThrow(() -> new ProductNotFoundException("Producto no encontrado con id: " + id));
        product.setIsActive(Boolean.FALSE);
        productRepository.save(product);
        log.info("Producto desactivado (soft-delete) id={}", id);
    }

    private void attachBarcodes(Product product, List<CreateBarcodeRequest> barcodeRequests) {
        if (barcodeRequests == null || barcodeRequests.isEmpty()) {
            return;
        }
        Set<String> seenBarcodes = new HashSet<>();
        for (CreateBarcodeRequest req : barcodeRequests) {
            String code = normalize(req.barcode());
            if (code == null) {
                continue;
            }
            if (!seenBarcodes.add(code)) {
                throw new DuplicateProductException("Código de barras duplicado en la solicitud: " + code);
            }
            if (productBarcodeRepository.existsByBarcode(code)) {
                throw new DuplicateProductException("Ya existe un producto con el código de barras: " + code);
            }

            ProductBarcode barcode = new ProductBarcode();
            barcode.setBarcode(code);
            barcode.setPackName(normalize(req.packName()));
            barcode.setConversionFactor(req.conversionFactor() != null ? req.conversionFactor() : BigDecimal.ONE);
            barcode.setOverrideSalePrice(req.overrideSalePrice());
            barcode.setIsPrimary(Boolean.TRUE.equals(req.isPrimary()));
            product.addBarcode(barcode);
        }
    }

    private PosProductResponse toDefaultProductResponse(Product product) {
        String code = product.getPluCode() != null ? product.getPluCode() : product.getSku();
        return toProductResponse(product, code);
    }

    private PosProductResponse toBarcodeResponse(ProductBarcode barcode) {
        Product product = barcode.getProduct();
        BigDecimal factor = barcode.getConversionFactor();
        BigDecimal finalPrice = barcode.getOverrideSalePrice() != null
                ? barcode.getOverrideSalePrice()
                : product.getSalePrice().multiply(factor).setScale(2, RoundingMode.HALF_UP);

        return new PosProductResponse(
                product.getId(),
                product.getSku(),
                product.getPluCode(),
                product.getName(),
                product.getUnitType(),
                barcode.getBarcode(),
                barcode.getPackName(),
                factor,
                product.getSalePrice(),
                finalPrice,
                product.getStockQuantity()
        );
    }

    private PosProductResponse toProductResponse(Product product, String scannedCode) {
        String defaultPackName = product.getUnitType() == UnitType.WEIGHT ? "Granel (Kg)" : "Unidad";
        return new PosProductResponse(
                product.getId(),
                product.getSku(),
                product.getPluCode(),
                product.getName(),
                product.getUnitType(),
                scannedCode,
                defaultPackName,
                BigDecimal.ONE.setScale(3, RoundingMode.UNNECESSARY),
                product.getSalePrice(),
                product.getSalePrice(),
                product.getStockQuantity()
        );
    }

    private String normalize(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
