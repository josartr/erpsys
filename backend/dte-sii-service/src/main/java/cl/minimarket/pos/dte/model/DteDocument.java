package cl.minimarket.pos.dte.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

@Entity
@Table(name = "dte_documents")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DteDocument {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "sale_id")
    private Long saleId;

    @Column(name = "dte_type", nullable = false)
    private Integer dteType;

    @Column(name = "folio", nullable = false)
    private Long folio;

    @Column(name = "rut_emisor", length = 20, nullable = false)
    private String rutEmisor;

    @Column(name = "rut_receptor", length = 20, nullable = false)
    private String rutReceptor;

    @Column(name = "razon_social_receptor", length = 200, nullable = false)
    private String razonSocialReceptor;

    @Column(name = "monto_neto", precision = 14, scale = 2, nullable = false)
    private BigDecimal montoNeto;

    @Column(name = "monto_iva", precision = 14, scale = 2, nullable = false)
    private BigDecimal montoIva;

    @Column(name = "monto_total", precision = 14, scale = 2, nullable = false)
    private BigDecimal montoTotal;

    @Column(name = "ref_dte_type")
    private Integer refDteType;

    @Column(name = "ref_folio")
    private Long refFolio;

    @Column(name = "ref_date")
    private LocalDate refDate;

    @Column(name = "ref_cod_ref")
    private Integer refCodRef;

    @Column(name = "ref_reason", length = 255)
    private String refReason;

    @Column(name = "sii_track_id", length = 100)
    private String siiTrackId;

    @Enumerated(EnumType.STRING)
    @Column(name = "sii_status", length = 30, nullable = false)
    private DteStatus siiStatus;

    @Column(name = "sii_glosa", length = 255)
    private String siiGlosa;

    @Column(name = "xml_content", columnDefinition = "TEXT", nullable = false)
    private String xmlContent;

    @Column(name = "ted_xml", columnDefinition = "TEXT")
    private String tedXml;

    @Builder.Default
    @Column(name = "signed", nullable = false)
    private Boolean signed = Boolean.FALSE;

    @Column(name = "envio_dte_xml", columnDefinition = "TEXT")
    private String envioDteXml;

    @Column(name = "emitted_by", length = 150)
    private String emittedBy;

    @Column(name = "emitted_at", nullable = false, updatable = false)
    private OffsetDateTime emittedAt;

    @PrePersist
    void onCreate() {
        this.emittedAt = OffsetDateTime.now();
        if (this.signed == null) {
            this.signed = Boolean.FALSE;
        }
    }
}
