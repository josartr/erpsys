package cl.minimarket.pos.dte.adapter;

import cl.minimarket.pos.dte.model.DteDocument;
import cl.minimarket.pos.dte.model.DteStatus;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Adaptador SII simulado para desarrollo, pruebas locales y Docker sin certificado digital PKCS#12.
 * Reemplazable vía sii.provider=http por HttpSiiGatewayAdapter sin modificar la lógica de negocio.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "sii.provider", havingValue = "mock", matchIfMissing = true)
public class MockSiiGatewayAdapter implements SiiGatewayAdapter {

    @Override
    public SiiSubmissionResult submitDte(DteDocument document, String dteXml) {
        String trackId = "SII-MOCK-" + document.getDteType() + "-" + document.getFolio() + "-"
                + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        log.info("MockSiiGatewayAdapter emitió DTE tipo={} folio={} trackId={}",
                document.getDteType(), document.getFolio(), trackId);
        return new SiiSubmissionResult(
                trackId,
                DteStatus.ACCEPTED,
                "DTE aceptado en modo certificación simulada (Mock SII Adapter)"
        );
    }

    @Override
    public SiiStatusResult queryStatus(String trackId) {
        log.info("MockSiiGatewayAdapter consultó estado trackId={}", trackId);
        return new SiiStatusResult(
                DteStatus.ACCEPTED,
                "EPR - Envío Procesado y Aceptado (Mock SII Adapter)"
        );
    }
}
