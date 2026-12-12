import { useCallback, useEffect, useState } from 'react';
import { erpApi } from '../api/erpApi';
import { DEMO_MARGIN_REPORT, DEMO_SUPPLIER_SUMMARIES } from '../data/demoData';
import type { AuthSession, MarginReport, SupplierSummary } from '../types/erp';
import { formatClp, formatDate } from '../utils/format';
import { XmlImportPanel } from './XmlImportPanel';

interface Props {
  session: AuthSession;
  onDataChanged: () => void;
}

export function SuppliersMarginsPanel({ session, onDataChanged }: Props) {
  const [subTab, setSubTab] = useState<'margins' | 'suppliers' | 'xml'>('margins');
  const [suppliers, setSuppliers] = useState<SupplierSummary[]>([]);
  const [margins, setMargins] = useState<MarginReport | null>(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const loadReports = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      if (session.demoMode) {
        setSuppliers(DEMO_SUPPLIER_SUMMARIES);
        setMargins(DEMO_MARGIN_REPORT);
      } else {
        const [sup, mar] = await Promise.all([
          erpApi.getSuppliersSummary(session.token),
          erpApi.getMarginReport(session.token),
        ]);
        setSuppliers(sup);
        setMargins(mar);
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Error cargando reportes de proveedores y márgenes');
    } finally {
      setLoading(false);
    }
  }, [session]);

  useEffect(() => {
    loadReports();
  }, [loadReports]);

  return (
    <div>
      <div className="page-header">
        <div>
          <h2>Proveedores, Importación XML y Márgenes</h2>
          <p className="page-subtitle">
            Control de compras DTE 33 de proveedores y análisis de rentabilidad estimada (precio de venta vs último costo XML).
          </p>
        </div>
        <button type="button" className="btn btn-secondary" onClick={loadReports} disabled={loading}>
          {loading ? 'Cargando...' : 'Refrescar Reportes'}
        </button>
      </div>

      <div className="subtabs" role="tablist">
        <button
          type="button"
          className={`subtab ${subTab === 'margins' ? 'active' : ''}`}
          onClick={() => setSubTab('margins')}
        >
          Reporte de Márgenes
        </button>
        <button
          type="button"
          className={`subtab ${subTab === 'suppliers' ? 'active' : ''}`}
          onClick={() => setSubTab('suppliers')}
        >
          Consolidado Proveedores ({suppliers.length})
        </button>
        <button
          type="button"
          className={`subtab ${subTab === 'xml' ? 'active' : ''}`}
          onClick={() => setSubTab('xml')}
        >
          Importar Factura XML (DTE 33)
        </button>
      </div>

      {error && <div className="alert alert-error">{error}</div>}

      {subTab === 'margins' && margins && (
        <div>
          <section className="kpi-grid">
            <article className="kpi-card hero-featured">
              <div className="kpi-label">Margen Bruto Promedio</div>
              <div className="kpi-value mono">{margins.averageMarginPercent.toFixed(2)}%</div>
              <div className="kpi-meta">
                {margins.productsWithXmlCost} de {margins.totalProductsAnalyzed} productos con costo XML
              </div>
            </article>
            <article className="kpi-card">
              <div className="kpi-label">Valor Venta en Stock</div>
              <div className="kpi-value mono">{formatClp(margins.totalEstimatedStockValue)}</div>
              <div className="kpi-meta">Stock actual valorizado a PVP</div>
            </article>
            <article className="kpi-card">
              <div className="kpi-label">Costo Estimado Stock</div>
              <div className="kpi-value mono">{formatClp(margins.totalEstimatedStockCost)}</div>
              <div className="kpi-meta">Último costo XML o catálogo</div>
            </article>
            <article className="kpi-card">
              <div className="kpi-label">Utilidad Bruta Potencial</div>
              <div className="kpi-value mono" style={{ color: 'var(--success)' }}>
                {formatClp(margins.totalEstimatedGrossProfit)}
              </div>
              <div className="kpi-meta">Margen proyectado del inventario</div>
            </article>
          </section>

          <section className="panel">
            <div className="panel-title">
              <span>Detalle de Rentabilidad por Producto</span>
              <span className="badge badge-hero">{margins.items.length} ítems</span>
            </div>
            <div className="table-wrap">
              <table className="data-table">
                <thead>
                  <tr>
                    <th>Producto</th>
                    <th>Origen Costo</th>
                    <th style={{ textAlign: 'right' }}>Costo Efectivo</th>
                    <th style={{ textAlign: 'right' }}>PVP (c/IVA)</th>
                    <th style={{ textAlign: 'right' }}>Precio Neto</th>
                    <th style={{ textAlign: 'right' }}>Margen Bruto</th>
                    <th style={{ textAlign: 'right' }}>Margen Neto</th>
                    <th style={{ textAlign: 'right' }}>Utilidad Stock</th>
                  </tr>
                </thead>
                <tbody>
                  {margins.items.map((item) => (
                    <tr key={item.productId}>
                      <td>
                        <strong>{item.name}</strong>
                        <div className="mono" style={{ fontSize: 11, color: 'var(--ink-500)' }}>
                          {item.sku || `#${item.productId}`} · Stock {item.stockQuantity}
                          {item.lastInvoiceFolio ? ` · Fac #${item.lastInvoiceFolio}` : ''}
                        </div>
                      </td>
                      <td>
                        <span className={`badge ${item.costSource === 'XML_INVOICE' ? 'badge-hero' : 'badge-slate'}`}>
                          {item.costSource === 'XML_INVOICE' ? 'Factura XML' : 'Catálogo'}
                        </span>
                      </td>
                      <td className="mono" style={{ textAlign: 'right' }}>{formatClp(item.effectiveCost)}</td>
                      <td className="mono" style={{ textAlign: 'right', fontWeight: 600 }}>{formatClp(item.salePrice)}</td>
                      <td className="mono" style={{ textAlign: 'right' }}>{formatClp(item.netSalePrice)}</td>
                      <td className="mono" style={{ textAlign: 'right' }}>
                        <span className={`badge ${item.unitMarginPercent >= 25 ? 'badge-green' : item.unitMarginPercent >= 15 ? 'badge-amber' : 'badge-red'}`}>
                          {item.unitMarginPercent.toFixed(1)}%
                        </span>
                      </td>
                      <td className="mono" style={{ textAlign: 'right', color: item.netMarginPercent >= 0 ? 'var(--ink-950)' : 'var(--danger)' }}>
                        {item.netMarginPercent.toFixed(1)}%
                      </td>
                      <td className="mono" style={{ textAlign: 'right', fontWeight: 700, color: 'var(--success)' }}>
                        {formatClp(item.estimatedStockProfit)}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </section>
        </div>
      )}

      {subTab === 'suppliers' && (
        <section className="panel">
          <div className="panel-title">
            <span>Consolidado de Facturas XML por Proveedor</span>
            <span className="badge badge-hero">{suppliers.length} proveedor(es)</span>
          </div>

          {suppliers.length === 0 ? (
            <div className="empty-state">
              No hay facturas XML importadas aún. Usa la pestaña <strong>Importar Factura XML</strong> para cargar una factura DTE 33.
            </div>
          ) : (
            <div className="table-wrap">
              <table className="data-table">
                <thead>
                  <tr>
                    <th>RUT Proveedor</th>
                    <th>Razón Social</th>
                    <th style={{ textAlign: 'right' }}>Facturas</th>
                    <th style={{ textAlign: 'right' }}>Neto</th>
                    <th style={{ textAlign: 'right' }}>IVA</th>
                    <th style={{ textAlign: 'right' }}>Total Compras</th>
                    <th>Última Emisión</th>
                    <th>Folios</th>
                  </tr>
                </thead>
                <tbody>
                  {suppliers.map((s) => (
                    <tr key={s.supplierRut}>
                      <td className="mono" style={{ fontWeight: 600 }}>{s.supplierRut}</td>
                      <td><strong>{s.supplierName}</strong></td>
                      <td className="mono" style={{ textAlign: 'right' }}>{s.invoiceCount}</td>
                      <td className="mono" style={{ textAlign: 'right' }}>{formatClp(s.totalNetAmount)}</td>
                      <td className="mono" style={{ textAlign: 'right' }}>{formatClp(s.totalTaxAmount)}</td>
                      <td className="mono" style={{ textAlign: 'right', fontWeight: 700, color: 'var(--hero)' }}>
                        {formatClp(s.totalAmount)}
                      </td>
                      <td className="mono">{formatDate(s.lastInvoiceDate)}</td>
                      <td className="mono" style={{ fontSize: 12, color: 'var(--ink-500)' }}>
                        {s.folios.map((f) => `#${f}`).join(', ')}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>
      )}

      {subTab === 'xml' && (
        <XmlImportPanel
          session={session}
          onImported={() => {
            loadReports();
            onDataChanged();
          }}
        />
      )}
    </div>
  );
}
