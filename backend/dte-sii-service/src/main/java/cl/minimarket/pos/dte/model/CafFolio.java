package cl.minimarket.pos.dte.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.OffsetDateTime;

@Entity
@Table(name = "caf_folios")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CafFolio {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "dte_type", nullable = false)
    private Integer dteType;

    @Column(name = "range_start", nullable = false)
    private Long rangeStart;

    @Column(name = "range_end", nullable = false)
    private Long rangeEnd;

    @Column(name = "current_folio", nullable = false)
    private Long currentFolio;

    @Builder.Default
    @Column(name = "environment", length = 20, nullable = false)
    private String environment = "CERTIFICACION";

    @Builder.Default
    @Column(name = "active", nullable = false)
    private Boolean active = Boolean.TRUE;

    @Column(name = "rut_emisor", length = 20)
    private String rutEmisor;

    @Column(name = "authorization_date")
    private LocalDate authorizationDate;

    @Column(name = "caf_xml", columnDefinition = "TEXT")
    private String cafXml;

    @Column(name = "private_key_pem", columnDefinition = "TEXT")
    private String privateKeyPem;

    @Builder.Default
    @Column(name = "has_caf_xml", nullable = false)
    private Boolean hasCafXml = Boolean.FALSE;

    @Column(name = "loaded_at", nullable = false, updatable = false)
    private OffsetDateTime loadedAt;

    @PrePersist
    void onCreate() {
        this.loadedAt = OffsetDateTime.now();
        if (this.hasCafXml == null) {
            this.hasCafXml = Boolean.FALSE;
        }
    }

    public long remainingFolios() {
        long usedUpTo = Math.max(currentFolio, rangeStart - 1);
        return Math.max(0L, rangeEnd - usedUpTo);
    }

    public long allocateNextFolio() {
        long next = (currentFolio < rangeStart) ? rangeStart : currentFolio + 1;
        if (next > rangeEnd) {
            throw new IllegalStateException("Rango CAF agotado para DTE tipo " + dteType);
        }
        this.currentFolio = next;
        if (next == rangeEnd) {
            this.active = Boolean.FALSE;
        }
        return next;
    }
}
