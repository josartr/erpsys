package cl.minimarket.pos.inventory.repository;

import cl.minimarket.pos.inventory.model.Product;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface ProductRepository extends JpaRepository<Product, Long> {

    Optional<Product> findByIdAndIsActiveTrue(Long id);

    Optional<Product> findBySkuAndIsActiveTrue(String sku);

    Optional<Product> findByNameIgnoreCaseAndIsActiveTrue(String name);

    Optional<Product> findByPluCodeAndIsActiveTrue(String pluCode);

    List<Product> findAllByIsActiveTrueOrderByNameAsc();

    List<Product> findByIsActiveTrueAndStockQuantityGreaterThanOrderByNameAsc(BigDecimal stockQuantity);

    List<Product> findTop20ByNameContainingIgnoreCaseAndIsActiveTrueOrderByNameAsc(String name);

    @Query("""
            SELECT p
            FROM Product p
            WHERE p.isActive = true
              AND p.stockQuantity <= p.minStock
            ORDER BY p.stockQuantity ASC
            """)
    List<Product> findLowStockProducts();

    @Query("""
            SELECT p
            FROM Product p
            WHERE p.isActive = true
              AND p.stockQuantity <= :threshold
            ORDER BY p.stockQuantity ASC
            """)
    List<Product> findByStockAtMost(@Param("threshold") BigDecimal threshold);

    boolean existsBySku(String sku);

    boolean existsByPluCode(String pluCode);
}
