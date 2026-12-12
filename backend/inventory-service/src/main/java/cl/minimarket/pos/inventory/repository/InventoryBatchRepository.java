package cl.minimarket.pos.inventory.repository;

import cl.minimarket.pos.inventory.model.InventoryBatch;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface InventoryBatchRepository extends JpaRepository<InventoryBatch, Long> {

    List<InventoryBatch> findByProductIdOrderByExpirationDateAsc(Long productId);

    boolean existsByProductIdAndBatchNumber(Long productId, String batchNumber);

    @Query("""
            SELECT b FROM InventoryBatch b
            WHERE b.productId = :productId
              AND b.currentQuantity > 0
            ORDER BY CASE WHEN b.expirationDate IS NULL THEN 1 ELSE 0 END ASC,
                     b.expirationDate ASC,
                     b.receivedAt ASC,
                     b.id ASC
            """)
    List<InventoryBatch> findAvailableForFefo(@Param("productId") Long productId);

    @Query("""
            SELECT b FROM InventoryBatch b
            WHERE b.productId = :productId
              AND b.currentQuantity < b.initialQuantity
            ORDER BY CASE WHEN b.expirationDate IS NULL THEN 1 ELSE 0 END ASC,
                     b.expirationDate DESC,
                     b.receivedAt DESC,
                     b.id DESC
            """)
    List<InventoryBatch> findDepletedForRestore(@Param("productId") Long productId);

    @Query("""
            SELECT b FROM InventoryBatch b
            WHERE b.expirationDate IS NOT NULL
              AND b.expirationDate <= :cutoffDate
              AND b.currentQuantity > 0
            ORDER BY b.expirationDate ASC, b.id ASC
            """)
    List<InventoryBatch> findExpiringWithStock(@Param("cutoffDate") LocalDate cutoffDate);
}
