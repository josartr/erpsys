package cl.minimarket.pos.inventory.repository;

import cl.minimarket.pos.inventory.model.ProductBarcode;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface ProductBarcodeRepository extends JpaRepository<ProductBarcode, Long> {

    @Query("""
            SELECT pb
            FROM ProductBarcode pb
            JOIN FETCH pb.product p
            WHERE pb.barcode = :barcode
              AND p.isActive = true
            """)
    Optional<ProductBarcode> findActiveByBarcodeWithProduct(@Param("barcode") String barcode);

    boolean existsByBarcode(String barcode);
}
