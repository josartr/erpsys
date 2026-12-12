package cl.minimarket.pos.inventory.repository;

import cl.minimarket.pos.inventory.model.SupplierInvoice;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SupplierInvoiceRepository extends JpaRepository<SupplierInvoice, Long> {

    boolean existsBySupplierRutAndDteTypeAndFolio(String supplierRut, Integer dteType, Long folio);

    List<SupplierInvoice> findAllByOrderByImportedAtDesc();

    List<SupplierInvoice> findBySupplierRutIgnoreCaseOrderByImportedAtDesc(String supplierRut);
}
