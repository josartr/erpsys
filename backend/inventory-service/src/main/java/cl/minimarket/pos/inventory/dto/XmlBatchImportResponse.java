package cl.minimarket.pos.inventory.dto;

import java.util.List;

/**
 * Resultado de importación por lote para archivos EnvioDTE con uno o múltiples documentos DTE.
 */
public record XmlBatchImportResponse(
        int totalDocuments,
        int importedCount,
        int failedCount,
        List<XmlImportResponse> imported,
        List<BatchError> errors
) {
    public record BatchError(
            int documentIndex,
            Integer dteType,
            Long folio,
            String supplierRut,
            String error
    ) {
    }
}
