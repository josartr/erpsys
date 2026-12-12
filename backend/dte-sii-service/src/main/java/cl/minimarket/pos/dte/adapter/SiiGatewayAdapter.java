package cl.minimarket.pos.dte.adapter;

import cl.minimarket.pos.dte.model.DteDocument;
import cl.minimarket.pos.dte.model.DteStatus;

/**
 * Puerto/Adaptador desacoplado para el envío de DTE (Boletas 39 / Facturas 33 / NC 61)
 * hacia el SII de Chile (Maullin certificación, Palena producción, o broker autorizado).
 */
public interface SiiGatewayAdapter {

    SiiSubmissionResult submitDte(DteDocument document, String dteXml);

    SiiStatusResult queryStatus(String trackId);

    record SiiSubmissionResult(String trackId, DteStatus status, String glosa) {
    }

    record SiiStatusResult(DteStatus status, String glosa) {
    }
}
