package cl.minimarket.pos.inventory.repository;

import cl.minimarket.pos.inventory.model.SupplierInvoiceItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface SupplierInvoiceItemRepository extends JpaRepository<SupplierInvoiceItem, Long> {

    @Query("""
            SELECT i FROM SupplierInvoiceItem i
            JOIN FETCH i.invoice inv
            ORDER BY inv.importedAt DESC, i.id DESC
            """)
    List<SupplierInvoiceItem> findAllWithInvoiceOrderByLatest();
}
