package cl.minimarket.pos.inventory.model;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "supplier_invoices")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SupplierInvoice {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "supplier_rut", length = 20, nullable = false)
    private String supplierRut;

    @Column(name = "supplier_name", length = 200, nullable = false)
    private String supplierName;

    @Builder.Default
    @Column(name = "dte_type", nullable = false)
    private Integer dteType = 33;

    @Column(name = "folio", nullable = false)
    private Long folio;

    @Column(name = "issue_date")
    private LocalDate issueDate;

    @Builder.Default
    @Column(name = "net_amount", precision = 14, scale = 2, nullable = false)
    private BigDecimal netAmount = BigDecimal.ZERO;

    @Builder.Default
    @Column(name = "tax_amount", precision = 14, scale = 2, nullable = false)
    private BigDecimal taxAmount = BigDecimal.ZERO;

    @Builder.Default
    @Column(name = "total_amount", precision = 14, scale = 2, nullable = false)
    private BigDecimal totalAmount = BigDecimal.ZERO;

    @Builder.Default
    @Column(name = "items_processed", nullable = false)
    private Integer itemsProcessed = 0;

    @Column(name = "imported_by", length = 150)
    private String importedBy;

    @Column(name = "imported_at", nullable = false, updatable = false)
    private OffsetDateTime importedAt;

    @Builder.Default
    @OneToMany(mappedBy = "invoice", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<SupplierInvoiceItem> items = new ArrayList<>();

    @PrePersist
    void onCreate() {
        this.importedAt = OffsetDateTime.now();
    }

    public void addItem(SupplierInvoiceItem item) {
        items.add(item);
        item.setInvoice(this);
    }
}
