package cl.minimarket.pos.sales.model;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "sales")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Sale {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "cash_shift_id", nullable = false)
    private Long cashShiftId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "sale_number", length = 50, nullable = false, unique = true)
    private String saleNumber;

    @Builder.Default
    @Column(name = "subtotal_net", precision = 12, scale = 2, nullable = false)
    private BigDecimal subtotalNet = BigDecimal.ZERO;

    @Builder.Default
    @Column(name = "tax_total", precision = 12, scale = 2, nullable = false)
    private BigDecimal taxTotal = BigDecimal.ZERO;

    @Builder.Default
    @Column(name = "total_amount", precision = 12, scale = 2, nullable = false)
    private BigDecimal totalAmount = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method", length = 30, nullable = false)
    private PaymentMethod paymentMethod;

    @Column(name = "sii_dte_type")
    private Integer siiDteType;

    @Column(name = "sii_folio")
    private Long siiFolio;

    @Column(name = "sii_track_id", length = 100)
    private String siiTrackId;

    @Builder.Default
    @Column(name = "sii_status", length = 30, nullable = false)
    private String siiStatus = "PENDING";

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 20, nullable = false)
    private SaleStatus status = SaleStatus.COMPLETED;

    @Column(name = "cancelled_at")
    private OffsetDateTime cancelledAt;

    @Column(name = "cancelled_by")
    private Long cancelledBy;

    @Column(name = "cancellation_reason", length = 255)
    private String cancellationReason;

    @Column(name = "credit_note_folio")
    private Long creditNoteFolio;

    @Column(name = "credit_note_track_id", length = 100)
    private String creditNoteTrackId;

    @Column(name = "credit_note_status", length = 30)
    private String creditNoteStatus;

    @Column(name = "junaeb_voucher_code", length = 80)
    private String junaebVoucherCode;

    @Column(name = "junaeb_provider", length = 40)
    private String junaebProvider;

    @Column(name = "junaeb_beneficiary_rut", length = 20)
    private String junaebBeneficiaryRut;

    @Column(name = "junaeb_card_last4", length = 4)
    private String junaebCardLast4;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Builder.Default
    @OneToMany(mappedBy = "sale", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<SaleItem> items = new ArrayList<>();

    @PrePersist
    void onCreate() {
        this.createdAt = OffsetDateTime.now();
        if (this.status == null) {
            this.status = SaleStatus.COMPLETED;
        }
    }

    public void addItem(SaleItem item) {
        items.add(item);
        item.setSale(this);
    }
}
