import { useState } from 'react';
import { erpApi } from '../api/erpApi';
import type { AuthSession, EmittedDocument, SaleRecord } from '../types/erp';
import {
  buildJunaebVoucherText,
  buildMockXml,
  dteTypeLabel,
  formatClp,
  formatDateTime,
  paymentMethodLabel,
} from '../utils/format';

interface Props {
  session: AuthSession;
  sales: SaleRecord[];
  loading: boolean;
  onRefresh: () => void;
  onPreviewDocument: (doc: EmittedDocument) => void;
  onSaleCancelled: (cancelledSale: SaleRecord) => void;
}

export function SalesHistoryPanel({
  session,
  sales,
  loading,
  onRefresh,
  onPreviewDocument,
  onSaleCancelled,
}: Props) {
  const [search, setSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState<'ALL' | 'COMPLETED' | 'CANCELLED'>('ALL');
  const [cancelTarget, setCancelTarget] = useState<SaleRecord | null>(null);
  const [cancelReason, setCancelReason] = useState('Error de digitación en caja');
  const [busyId, setBusyId] = useState<number | null>(null);
  const [feedback, setFeedback] = useState<{ type: 'success' | 'error'; text: string } | null>(null);

  const filtered = sales.filter((s) => {
    if (statusFilter !== 'ALL' && s.status !== statusFilter) return false;
    const q = search.trim().toLowerCase();
    if (!q) return true;
    return (
      s.saleNumber.toLowerCase().includes(q) ||
      String(s.siiFolio || '').includes(q) ||
      String(s.creditNoteFolio || '').includes(q) ||
      (s.junaebVoucherCode || '').toLowerCase().includes(q) ||
      s.items.some((i) => i.productName.toLowerCase().includes(q))
    );
  });

  const handleOpenDocument = async (sale: SaleRecord, mode: 'original' | 'credit-note') => {
    setBusyId(sale.id);
    setFeedback(null);
    try {
      const items = sale.items.map((i) => ({
        name: i.productName,
        quantity: i.quantity,
        unitType: i.unitType,
        unitPrice: i.unitPrice,
        lineTotal: i.lineTotal,
      }));

      // Comprobante JUNAEB directo (sin folio SII) — se construye directo desde SaleRecord en Live y Demo
      if (mode === 'original' && sale.siiDteType === 0) {
        const baseVoucher = {
          saleId: sale.id,
          saleNumber: sale.saleNumber,
          dteType: 0 as const,
          folio: sale.id,
          siiTrackId: sale.junaebVoucherCode || sale.saleNumber,
          siiStatus: 'AUTHORIZED',
          paymentMethod: sale.paymentMethod,
          emittedAt: sale.createdAt,
          rutEmisor: '76.123.456-7',
          razonSocialEmisor: 'MINIMARKET ERP CHILE SPA',
          giroEmisor: 'VENTA AL POR MENOR DE ALIMENTOS Y BEBIDAS',
          dirEmisor: 'AV. PROVIDENCIA 1234',
          cmnaEmisor: 'PROVIDENCIA',
          rutReceptor: sale.junaebBeneficiaryRut || '66.666.666-6',
          razonSocialReceptor: 'BENEFICIARIO BECA BAES JUNAEB',
          subtotalNet: sale.subtotalNet,
          taxTotal: sale.taxTotal,
          totalAmount: sale.totalAmount,
          items,
          junaebVoucherCode: sale.junaebVoucherCode,
          junaebProvider: sale.junaebProvider || 'EDENRED',
          junaebBeneficiaryRut: sale.junaebBeneficiaryRut,
          junaebCardLast4: sale.junaebCardLast4,
        };
        onPreviewDocument({ ...baseVoucher, xmlContent: buildJunaebVoucherText(baseVoucher) });
        return;
      }

      if (session.demoMode) {
        const isNc = mode === 'credit-note';
        const baseDoc = {
          saleId: sale.id,
          saleNumber: sale.saleNumber,
          dteType: (isNc ? 61 : sale.siiDteType) as 39 | 33 | 61,
          folio: isNc ? (sale.creditNoteFolio ?? 1) : (sale.siiFolio ?? 1),
          siiTrackId: isNc ? (sale.creditNoteTrackId ?? 'SII-MOCK-61-DEMO') : (sale.siiTrackId ?? 'SII-MOCK'),
          siiStatus: isNc ? (sale.creditNoteStatus ?? 'ACCEPTED') : sale.siiStatus,
          paymentMethod: sale.paymentMethod,
          emittedAt: isNc ? (sale.cancelledAt ?? new Date().toISOString()) : sale.createdAt,
          rutEmisor: '76.123.456-7',
          razonSocialEmisor: 'MINIMARKET ERP CHILE SPA',
          giroEmisor: 'VENTA AL POR MENOR DE ALIMENTOS Y BEBIDAS',
          dirEmisor: 'AV. PROVIDENCIA 1234',
          cmnaEmisor: 'PROVIDENCIA',
          rutReceptor: sale.siiDteType === 33 ? '77.112.233-4' : '66.666.666-6',
          razonSocialReceptor: sale.siiDteType === 33 ? 'COMERCIAL CLIENTE SPA' : 'CONSUMIDOR FINAL',
          subtotalNet: sale.subtotalNet,
          taxTotal: sale.taxTotal,
          totalAmount: sale.totalAmount,
          items,
          refDteType: isNc ? sale.siiDteType : null,
          refFolio: isNc ? sale.siiFolio : null,
          refDate: isNc ? sale.createdAt.slice(0, 10) : null,
          refCodRef: isNc ? 1 : null,
          refReason: isNc ? (sale.cancellationReason ?? 'Anulación de venta POS') : null,
          junaebVoucherCode: sale.junaebVoucherCode,
          junaebProvider: sale.junaebProvider,
          junaebBeneficiaryRut: sale.junaebBeneficiaryRut,
          junaebCardLast4: sale.junaebCardLast4,
        };
        onPreviewDocument({ ...baseDoc, xmlContent: buildMockXml(baseDoc) });
        return;
      }

      const dtes = await erpApi.getDtesBySale(sale.id, session.token);
      const targetDte =
        mode === 'credit-note'
          ? dtes.find((d) => d.dteType === 61)
          : dtes.find((d) => d.dteType !== 61) || dtes[0];

      if (!targetDte) {
        throw new Error(
          mode === 'credit-note'
            ? 'No se encontró Nota de Crédito (DTE 61) registrada para esta venta.'
            : 'No se encontró documento DTE asociado a esta venta.'
        );
      }

      const xmlContent = await erpApi.getDteXmlById(targetDte.id, session.token);
      onPreviewDocument({
        saleId: sale.id,
        saleNumber: sale.saleNumber,
        dteType: targetDte.dteType,
        folio: targetDte.folio,
        siiTrackId: targetDte.siiTrackId,
        siiStatus: targetDte.siiStatus,
        paymentMethod: sale.paymentMethod,
        emittedAt: targetDte.emittedAt || sale.createdAt,
        rutEmisor: targetDte.rutEmisor || '76.123.456-7',
        razonSocialEmisor: 'MINIMARKET ERP CHILE SPA',
        giroEmisor: 'VENTA AL POR MENOR DE ALIMENTOS Y BEBIDAS',
        dirEmisor: 'AV. PROVIDENCIA 1234',
        cmnaEmisor: 'PROVIDENCIA',
        rutReceptor: targetDte.rutReceptor,
        razonSocialReceptor: targetDte.razonSocialReceptor,
        subtotalNet: targetDte.montoNeto,
        taxTotal: targetDte.montoIva,
        totalAmount: targetDte.montoTotal,
        items,
        xmlContent,
        refDteType: targetDte.refDteType,
        refFolio: targetDte.refFolio,
        refDate: targetDte.refDate,
        refCodRef: targetDte.refCodRef,
        refReason: targetDte.refReason,
        junaebVoucherCode: sale.junaebVoucherCode,
        junaebProvider: sale.junaebProvider,
        junaebBeneficiaryRut: sale.junaebBeneficiaryRut,
        junaebCardLast4: sale.junaebCardLast4,
      });
    } catch (err) {
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : 'Error cargando documento' });
    } finally {
      setBusyId(null);
    }
  };

  const handleConfirmCancel = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!cancelTarget) return;
    setBusyId(cancelTarget.id);
    setFeedback(null);
    try {
      const reason = cancelReason.trim() || `Anulación de venta ${cancelTarget.saleNumber}`;
      const hasSiiDte = cancelTarget.siiDteType > 0 && cancelTarget.siiFolio != null;
      let updated: SaleRecord;
      if (session.demoMode) {
        const nextNcFolio = hasSiiDte ? sales.filter((s) => s.creditNoteFolio != null).length + 1 : null;
        updated = {
          ...cancelTarget,
          status: 'CANCELLED',
          cancelledAt: new Date().toISOString(),
          cancelledBy: session.userId,
          cancellationReason: reason,
          creditNoteFolio: nextNcFolio,
          creditNoteTrackId: nextNcFolio ? `SII-MOCK-61-${nextNcFolio}-DEMO` : null,
          creditNoteStatus: nextNcFolio ? 'ACCEPTED' : null,
        };
      } else {
        updated = await erpApi.cancelSale(cancelTarget.id, reason, session.token);
      }
      onSaleCancelled(updated);
      setCancelTarget(null);
      setFeedback({
        type: 'success',
        text: updated.creditNoteFolio
          ? `Venta ${updated.saleNumber} anulada. Se emitió Nota de Crédito 61 Folio #${updated.creditNoteFolio} y se repuso el stock.`
          : `Venta ${updated.saleNumber} (Comprobante JUNAEB) anulada y stock repuesto correctamente.`,
      });
    } catch (err) {
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : 'Error anulando la venta' });
    } finally {
      setBusyId(null);
    }
  };

  return (
    <div>
      <div className="page-header">
        <div>
          <h2>Historial de Ventas y Anulaciones (NC 61 / JUNAEB)</h2>
          <p className="page-subtitle">
            Reimpresión de Boletas (39), Facturas (33), Comprobantes JUNAEB (BAES) y anulaciones con reposición de stock.
          </p>
        </div>
        <button type="button" className="btn btn-secondary" onClick={onRefresh} disabled={loading}>
          {loading ? 'Actualizando...' : 'Actualizar Historial'}
        </button>
      </div>

      {feedback && (
        <div className={`alert ${feedback.type === 'success' ? 'alert-success' : 'alert-error'}`}>
          {feedback.text}
        </div>
      )}

      <section className="panel">
        <div className="toolbar">
          <div style={{ flex: 1, maxWidth: 360 }}>
            <input
              type="search"
              placeholder="Buscar por N° venta, folio DTE, código JUNAEB o producto..."
              value={search}
              onChange={(e) => setSearch(e.target.value)}
            />
          </div>
          <div className="toolbar-group">
            <select
              aria-label="Filtrar por estado"
              style={{ width: 170 }}
              value={statusFilter}
              onChange={(e) => setStatusFilter(e.target.value as 'ALL' | 'COMPLETED' | 'CANCELLED')}
            >
              <option value="ALL">Todos los estados</option>
              <option value="COMPLETED">Solo Vigentes</option>
              <option value="CANCELLED">Solo Anuladas</option>
            </select>
            <span className="badge badge-hero">{filtered.length} registro(s)</span>
          </div>
        </div>

        {filtered.length === 0 ? (
          <div className="empty-state">No hay ventas que coincidan con el filtro seleccionado.</div>
        ) : (
          <div className="table-wrap">
            <table className="data-table">
              <thead>
                <tr>
                  <th>N° Venta / Fecha</th>
                  <th>Documento / Comprobante</th>
                  <th>Pago</th>
                  <th>Ítems</th>
                  <th style={{ textAlign: 'right' }}>Total CLP</th>
                  <th>Estado</th>
                  <th style={{ textAlign: 'right' }}>Acciones</th>
                </tr>
              </thead>
              <tbody>
                {filtered.map((sale) => {
                  const isCancelled = sale.status === 'CANCELLED';
                  const isJunaebOnly = sale.siiDteType === 0;
                  return (
                    <tr key={sale.id}>
                      <td>
                        <strong className="mono">{sale.saleNumber}</strong>
                        <div style={{ fontSize: 11.5, color: 'var(--ink-500)' }}>{formatDateTime(sale.createdAt)}</div>
                      </td>
                      <td>
                        <div style={{ fontWeight: 600 }}>{dteTypeLabel(sale.siiDteType)}</div>
                        <div className="mono" style={{ fontSize: 11.5, color: 'var(--ink-500)' }}>
                          {isJunaebOnly
                            ? `${sale.junaebVoucherCode || 'JUNAEB'} · ${sale.junaebProvider || 'EDENRED'}`
                            : `Folio #${sale.siiFolio ?? '—'} · ${sale.siiStatus}`}
                        </div>
                      </td>
                      <td>
                        {sale.paymentMethod === 'JUNAEB' ? (
                          <span className="badge badge-hero">{paymentMethodLabel(sale.paymentMethod)}</span>
                        ) : (
                          paymentMethodLabel(sale.paymentMethod)
                        )}
                      </td>
                      <td style={{ fontSize: 12, color: 'var(--ink-700)' }}>
                        {sale.items.length} ítem(s)
                        {sale.items[0] && (
                          <div style={{ fontSize: 11, color: 'var(--ink-500)' }}>
                            {sale.items[0].productName}{sale.items.length > 1 ? ` +${sale.items.length - 1}` : ''}
                          </div>
                        )}
                      </td>
                      <td className="mono" style={{ textAlign: 'right', fontWeight: 700, textDecoration: isCancelled ? 'line-through' : 'none', color: isCancelled ? 'var(--ink-400)' : 'var(--ink-950)' }}>
                        {formatClp(sale.totalAmount)}
                      </td>
                      <td>
                        {isCancelled ? (
                          <div>
                            <span className="badge badge-red">ANULADA</span>
                            {sale.creditNoteFolio && (
                              <div className="mono" style={{ fontSize: 11, color: 'var(--danger)', marginTop: 3 }}>
                                NC 61 Folio #{sale.creditNoteFolio}
                              </div>
                            )}
                          </div>
                        ) : (
                          <span className="badge badge-green">VIGENTE</span>
                        )}
                      </td>
                      <td style={{ textAlign: 'right' }}>
                        <div className="toolbar-group" style={{ justifyContent: 'flex-end' }}>
                          <button
                            type="button"
                            className="btn btn-secondary btn-sm"
                            disabled={busyId === sale.id}
                            onClick={() => handleOpenDocument(sale, 'original')}
                          >
                            {isJunaebOnly ? 'Ver Comprobante' : 'Reimprimir DTE'}
                          </button>
                          {isCancelled && sale.creditNoteFolio && (
                            <button
                              type="button"
                              className="btn btn-secondary btn-sm"
                              disabled={busyId === sale.id}
                              onClick={() => handleOpenDocument(sale, 'credit-note')}
                            >
                              Ver NC 61
                            </button>
                          )}
                          {session.role === 'ADMIN' && !isCancelled && (
                            <button
                              type="button"
                              className="btn btn-danger-soft btn-sm"
                              disabled={busyId === sale.id}
                              onClick={() => {
                                setCancelTarget(sale);
                                setCancelReason('Error de digitación en caja');
                              }}
                            >
                              {isJunaebOnly ? 'Anular' : 'Anular (NC 61)'}
                            </button>
                          )}
                        </div>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
      </section>

      {/* Modal Confirmación Anulación */}
      {cancelTarget && (
        <div className="modal-backdrop" role="dialog" aria-modal="true">
          <div className="modal-card">
            <div className="modal-header">
              <h3>
                {cancelTarget.siiDteType === 0
                  ? 'Anular Comprobante JUNAEB (BAES)'
                  : 'Anular Venta con Nota de Crédito (DTE 61)'}
              </h3>
              <button type="button" className="btn btn-secondary btn-sm" onClick={() => setCancelTarget(null)}>Cerrar</button>
            </div>
            <div className="alert alert-info">
              Se anulará la venta <strong className="mono">{cancelTarget.saleNumber}</strong> ({dteTypeLabel(cancelTarget.siiDteType)}
              {cancelTarget.siiDteType === 0
                ? ` · ${cancelTarget.junaebVoucherCode || 'BAES'}`
                : ` Folio #${cancelTarget.siiFolio}`}
              ) por <strong className="mono">{formatClp(cancelTarget.totalAmount)}</strong>.{' '}
              {cancelTarget.siiDteType === 0
                ? `Se repondrá automáticamente el stock de sus ${cancelTarget.items.length} ítem(s).`
                : `Esto emitirá una Nota de Crédito Electrónica (DTE 61) y repondrá el stock de sus ${cancelTarget.items.length} ítem(s).`}
            </div>
            <form onSubmit={handleConfirmCancel}>
              <div className="field">
                <label htmlFor="cancel-reason">Motivo de Anulación *</label>
                <input
                  id="cancel-reason"
                  type="text"
                  required
                  maxLength={255}
                  value={cancelReason}
                  onChange={(e) => setCancelReason(e.target.value)}
                  placeholder="Ej: Devolución de mercadería / error en medio de pago"
                />
              </div>
              <div className="modal-actions">
                <button type="button" className="btn btn-secondary" onClick={() => setCancelTarget(null)}>Cancelar</button>
                <button type="submit" className="btn btn-danger" disabled={busyId === cancelTarget.id}>
                  {busyId === cancelTarget.id
                    ? 'Procesando anulación...'
                    : cancelTarget.siiDteType === 0
                      ? 'Confirmar Anulación y Reponer Stock'
                      : 'Confirmar Anulación y Emitir NC 61'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}
