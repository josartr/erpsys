import { useMemo, useState } from 'react';
import type { EmittedDocument } from '../types/erp';
import { dteTypeLabel, formatClp, formatDate, paymentMethodLabel } from '../utils/format';

interface Props {
  document: EmittedDocument;
}

/**
 * Genera una matriz determinística visual estilo PDF417 representando el Timbre Electrónico SII (TED)
 * o código de verificación del Comprobante JUNAEB (BAES).
 */
function TedBarcodeSvg({ seed, label }: { seed: string; label: string }) {
  const bars = useMemo(() => {
    let hash = 2166136261;
    for (let i = 0; i < seed.length; i++) {
      hash ^= seed.charCodeAt(i);
      hash = Math.imul(hash, 16777619);
    }
    const rows = 9;
    const cols = 42;
    const cells: Array<{ x: number; y: number; w: number }> = [];
    for (let r = 0; r < rows; r++) {
      cells.push({ x: 0, y: r * 6, w: 6 });
      cells.push({ x: 9, y: r * 6, w: 2 });
      cells.push({ x: (cols + 4) * 4, y: r * 6, w: 6 });
      for (let c = 0; c < cols; c++) {
        hash ^= hash << 13;
        hash ^= hash >>> 17;
        hash ^= hash << 5;
        if ((hash & 3) !== 0) {
          cells.push({ x: 14 + c * 4, y: r * 6, w: (hash & 1) === 0 ? 2.8 : 1.7 });
        }
      }
    }
    return cells;
  }, [seed]);

  return (
    <svg viewBox="0 0 190 54" width="220" height="62" role="img" aria-label={label}>
      <rect width="190" height="54" fill="#ffffff" />
      {bars.map((bar, idx) => (
        <rect key={idx} x={bar.x} y={bar.y} width={bar.w} height="4.8" fill="#111827" />
      ))}
    </svg>
  );
}

export function SiiDocumentPreview({ document }: Props) {
  const [showRaw, setShowRaw] = useState(false);
  const isJunaebVoucher = document.dteType === 0;
  const isBoleta = document.dteType === 39;
  const isCreditNote = document.dteType === 61;
  const isThermal = isBoleta || isJunaebVoucher;
  const formattedFolio = String(document.folio).padStart(6, '0');
  const formattedDate = new Date(document.emittedAt).toLocaleString('es-CL', {
    dateStyle: 'medium',
    timeStyle: 'short',
  });

  const docTitle = isJunaebVoucher
    ? 'COMPROBANTE JUNAEB (BAES)'
    : isBoleta
      ? 'BOLETA ELECTRÓNICA'
      : isCreditNote
        ? 'NOTA DE CRÉDITO ELECTRÓNICA'
        : 'FACTURA ELECTRÓNICA';

  return (
    <div>
      <div className="no-print" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 14, flexWrap: 'wrap', gap: 8 }}>
        <div style={{ display: 'flex', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
          {isJunaebVoucher ? (
            <>
              <span className="badge badge-hero">BECA BAES · {document.junaebProvider || 'EDENRED'}</span>
              <span className="badge badge-green">AUTORIZADO</span>
              <span className="mono" style={{ fontSize: 12, color: 'var(--ink-500)' }}>
                Cód.: {document.junaebVoucherCode || document.siiTrackId}
              </span>
            </>
          ) : (
            <>
              <span className={`badge ${isCreditNote ? 'badge-red' : 'badge-green'}`}>
                SII: {document.siiStatus}
              </span>
              <span className="badge badge-hero">{dteTypeLabel(document.dteType)}</span>
              <span className="mono" style={{ fontSize: 12, color: 'var(--ink-500)' }}>
                Track ID: {document.siiTrackId}
              </span>
            </>
          )}
        </div>
        <div style={{ display: 'flex', gap: 8 }}>
          <button type="button" className="btn btn-secondary" onClick={() => setShowRaw((v) => !v)}>
            {showRaw
              ? 'Ver Documento Imprimible'
              : isJunaebVoucher
                ? 'Ver Ticket Texto Plano'
                : 'Ver XML DTE + TED'}
          </button>
          <button type="button" className="btn btn-primary" onClick={() => window.print()}>
            Imprimir / Guardar PDF
          </button>
        </div>
      </div>

      {showRaw ? (
        <pre className="xml-viewer mono">{document.xmlContent}</pre>
      ) : (
        <article className={`sii-sheet ${isThermal ? 'boleta-mode' : ''}`}>
          <div className="sii-header">
            <div className="sii-emitter">
              <h2>{document.razonSocialEmisor}</h2>
              <p><strong>Giro:</strong> {document.giroEmisor}</p>
              <p><strong>Casa Matriz:</strong> {document.dirEmisor}, {document.cmnaEmisor}</p>
              <p><strong>Fecha Emisión:</strong> {formattedDate}</p>
              <p><strong>N° Venta Interna:</strong> <span className="mono">{document.saleNumber}</span></p>
            </div>
            <div>
              {isJunaebVoucher ? (
                <>
                  <div className="junaeb-box">
                    <div className="rut">R.U.T.: {document.rutEmisor}</div>
                    <div className="doc-type">{docTitle}</div>
                    <div className="folio mono">{document.junaebVoucherCode || `N° ${formattedFolio}`}</div>
                  </div>
                  <div className="junaeb-office">OPERADOR BAES — {document.junaebProvider || 'EDENRED'}</div>
                </>
              ) : (
                <>
                  <div className="sii-red-box">
                    <div className="rut">R.U.T.: {document.rutEmisor}</div>
                    <div className="doc-type">{docTitle}</div>
                    <div className="folio mono">N° {formattedFolio}</div>
                  </div>
                  <div className="sii-office">S.I.I. - {document.cmnaEmisor}</div>
                </>
              )}
            </div>
          </div>

          <div className="sii-receptor">
            {isJunaebVoucher ? (
              <>
                <div><strong>Beneficio:</strong> Beca BAES JUNAEB</div>
                <div><strong>Operador:</strong> <span className="mono">{document.junaebProvider || 'EDENRED'}</span></div>
                {document.junaebBeneficiaryRut && (
                  <div><strong>RUT Beneficiario:</strong> <span className="mono">{document.junaebBeneficiaryRut}</span></div>
                )}
                {document.junaebCardLast4 && (
                  <div><strong>Tarjeta BAES:</strong> <span className="mono">**** {document.junaebCardLast4}</span></div>
                )}
                <div><strong>Forma de Pago:</strong> {paymentMethodLabel(document.paymentMethod)}</div>
              </>
            ) : (
              <>
                <div><strong>Señor(es):</strong> {document.razonSocialReceptor}</div>
                <div><strong>R.U.T.:</strong> <span className="mono">{document.rutReceptor}</span></div>
                {!isBoleta && document.giroReceptor && <div><strong>Giro:</strong> {document.giroReceptor}</div>}
                <div><strong>Forma de Pago:</strong> {paymentMethodLabel(document.paymentMethod)}</div>
              </>
            )}
          </div>

          {!isJunaebVoucher && document.paymentMethod === 'JUNAEB' && document.junaebVoucherCode && (
            <div className="junaeb-strip">
              <strong>RESPALDO PAGO JUNAEB (BAES):</strong>{' '}
              Operador <span className="mono">{document.junaebProvider || 'EDENRED'}</span> · Cód. Autorización{' '}
              <strong className="mono">{document.junaebVoucherCode}</strong>
              {document.junaebCardLast4 ? ` · Tarjeta **** ${document.junaebCardLast4}` : ''}
            </div>
          )}

          {isCreditNote && document.refDteType && document.refFolio && (
            <div className="sii-reference-box">
              <strong>DOCUMENTO DE REFERENCIA (SII):</strong>{' '}
              Anula {dteTypeLabel(document.refDteType)} <strong>Folio N° {document.refFolio}</strong>
              {document.refDate ? ` del ${formatDate(document.refDate)}` : ''}
              {' · '}Cód. Ref: <span className="mono">{document.refCodRef ?? 1}</span>
              {document.refReason ? ` — Motivo: ${document.refReason}` : ''}
            </div>
          )}

          <table className="sii-items">
            <thead>
              <tr>
                <th>Descripción</th>
                <th style={{ textAlign: 'right' }}>Cant.</th>
                <th style={{ textAlign: 'right' }}>P. Unit.</th>
                <th style={{ textAlign: 'right' }}>Total</th>
              </tr>
            </thead>
            <tbody>
              {document.items.map((item, idx) => (
                <tr key={idx}>
                  <td>{item.name}</td>
                  <td className="mono" style={{ textAlign: 'right' }}>
                    {item.unitType === 'WEIGHT' ? `${item.quantity.toFixed(3)} kg` : item.quantity}
                  </td>
                  <td className="mono" style={{ textAlign: 'right' }}>{formatClp(item.unitPrice)}</td>
                  <td className="mono" style={{ textAlign: 'right', fontWeight: 600 }}>{formatClp(item.lineTotal)}</td>
                </tr>
              ))}
            </tbody>
          </table>

          <div className="sii-footer">
            <div className="sii-ted">
              <TedBarcodeSvg
                seed={`${document.rutEmisor}|${document.dteType}|${document.junaebVoucherCode || document.folio}|${document.totalAmount}|${document.siiTrackId}`}
                label={isJunaebVoucher ? 'Código de verificación Comprobante JUNAEB' : 'Timbre Electrónico SII PDF417'}
              />
              <div className="sii-ted-caption">
                {isJunaebVoucher ? (
                  <>
                    <strong>Comprobante Válido Beca BAES JUNAEB</strong><br />
                    Uso exclusivo alimentos autorizados — Prohibida la venta de alcohol, tabaco o canje por dinero.
                  </>
                ) : (
                  <>
                    <strong>Timbre Electrónico SII</strong><br />
                    Res. Ex. SII N° 80 de 2014 — Verifique documento en www.sii.cl
                  </>
                )}
              </div>
            </div>

            <div className="sii-totals mono">
              <div className="sii-totals-line">
                <span>Monto Neto</span>
                <span>{formatClp(document.subtotalNet)}</span>
              </div>
              <div className="sii-totals-line">
                <span>I.V.A. (19%)</span>
                <span>{formatClp(document.taxTotal)}</span>
              </div>
              <div className="sii-totals-line total">
                <span>TOTAL</span>
                <span>{formatClp(document.totalAmount)}</span>
              </div>
            </div>
          </div>
        </article>
      )}
    </div>
  );
}
