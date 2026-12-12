import type { ErpOverview } from '../types/erp';
import { formatClp, formatDate, paymentMethodLabel } from '../utils/format';

interface Props {
  overview: ErpOverview | null;
  loading: boolean;
  error: string | null;
  onRefresh: () => void;
  onNavigate: (tab: 'pos' | 'products' | 'suppliers' | 'sales' | 'caf') => void;
}

export function ErpDashboard({ overview, loading, error, onRefresh, onNavigate }: Props) {
  const daily = overview?.dailySalesSummary;
  const inv = overview?.inventorySummary;
  const lowStock = overview?.lowStockAlerts ?? [];
  const expiring = overview?.expiringBatches ?? [];
  const cafs = overview?.cafFolios ?? [];

  const totalCafRemaining = cafs.reduce((sum, c) => sum + (c.remainingFolios ?? 0), 0);
  const paymentEntries = Object.entries(daily?.totalsByPaymentMethod ?? {});
  const maxPaymentValue = paymentEntries.reduce((max, [, val]) => Math.max(max, Number(val) || 0), 1);

  return (
    <div>
      <div className="page-header">
        <div>
          <h2>Dashboard Ejecutivo ERP</h2>
          <p className="page-subtitle">
            Resumen operativo en tiempo real desde <code>GET /api/bff/erp-overview</code> — ventas, inventario FEFO y folios SII.
          </p>
        </div>
        <div className="toolbar-group">
          <button type="button" className="btn btn-secondary" onClick={onRefresh} disabled={loading}>
            {loading ? 'Actualizando...' : 'Actualizar KPIs'}
          </button>
          <button type="button" className="btn btn-primary" onClick={() => onNavigate('pos')}>
            Ir a Caja POS
          </button>
        </div>
      </div>

      {error && <div className="alert alert-error">{error}</div>}

      <section className="kpi-grid" aria-label="Indicadores clave del ERP">
        <article className="kpi-card hero-featured">
          <div className="kpi-label">Ventas del Día (Bruto)</div>
          <div className="kpi-value mono">{formatClp(daily?.totalGrossAmount ?? 0)}</div>
          <div className="kpi-meta">
            {daily?.totalSalesCount ?? 0} venta(s) vigente(s) · Neto {formatClp(daily?.totalNetAmount ?? 0)}
          </div>
        </article>

        <article className="kpi-card">
          <div className="kpi-label">Valorización de Inventario</div>
          <div className="kpi-value mono">{formatClp(inv?.estimatedInventoryValue ?? 0)}</div>
          <div className="kpi-meta">
            {inv?.totalAvailableProducts ?? 0} productos activos ({inv?.unitProductsCount ?? 0} unidad · {inv?.weightProductsCount ?? 0} granel)
          </div>
        </article>

        <article className="kpi-card">
          <div className="kpi-label">Alertas Stock y Vencimiento</div>
          <div className="kpi-value mono" style={{ color: lowStock.length + expiring.length > 0 ? 'var(--warning)' : 'var(--success)' }}>
            {lowStock.length + expiring.length}
          </div>
          <div className="kpi-meta">
            {lowStock.length} stock bajo · {expiring.length} lote(s) por vencer (30d)
          </div>
        </article>

        <article className="kpi-card">
          <div className="kpi-label">Folios CAF Disponibles</div>
          <div className="kpi-value mono">{totalCafRemaining.toLocaleString('es-CL')}</div>
          <div className="kpi-meta">
            {cafs.length} rango(s) activos (Boleta 39, Factura 33, NC 61)
          </div>
        </article>
      </section>

      <div className="dashboard-grid">
        <section className="panel">
          <div className="panel-title">
            <span>Ventas del Día por Medio de Pago</span>
            <button type="button" className="btn btn-secondary btn-sm" onClick={() => onNavigate('sales')}>
              Ver Historial
            </button>
          </div>

          {paymentEntries.length === 0 ? (
            <div className="empty-state">Aún no se registran ventas vigentes hoy.</div>
          ) : (
            <div className="bar-list">
              {paymentEntries.map(([method, amount]) => {
                const numeric = Number(amount) || 0;
                const pct = Math.max(4, Math.round((numeric / maxPaymentValue) * 100));
                return (
                  <div key={method}>
                    <div className="bar-item-head">
                      <strong>{paymentMethodLabel(method)}</strong>
                      <span className="mono" style={{ fontWeight: 700 }}>{formatClp(numeric)}</span>
                    </div>
                    <div className="bar-track">
                      <div className="bar-fill" style={{ width: `${pct}%` }} />
                    </div>
                  </div>
                );
              })}
            </div>
          )}
        </section>

        <section className="panel">
          <div className="panel-title">
            <span>Folios CAF Autorizados (SII)</span>
            <button type="button" className="btn btn-secondary btn-sm" onClick={() => onNavigate('caf')}>
              Gestionar CAF
            </button>
          </div>
          <div className="table-wrap">
            <table className="data-table">
              <thead>
                <tr>
                  <th>Tipo DTE</th>
                  <th>Último Usado</th>
                  <th>Disponibles</th>
                  <th>Ambiente</th>
                </tr>
              </thead>
              <tbody>
                {cafs.map((c) => (
                  <tr key={`${c.dteType}-${c.rangeStart}`}>
                    <td><strong>{c.dteType}</strong> — {c.dteTypeName}</td>
                    <td className="mono">{c.currentFolio}</td>
                    <td className="mono" style={{ fontWeight: 700, color: c.remainingFolios < 50 ? 'var(--danger)' : 'var(--hero)' }}>
                      {c.remainingFolios}
                    </td>
                    <td><span className="badge badge-slate">{c.environment}</span></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </section>
      </div>

      <div className="dashboard-grid">
        <section className="panel">
          <div className="panel-title">
            <span>Alertas de Lotes Próximos a Vencer (FEFO · 30 días)</span>
            <button type="button" className="btn btn-secondary btn-sm" onClick={() => onNavigate('products')}>
              Gestionar Lotes
            </button>
          </div>

          {expiring.length === 0 ? (
            <div className="empty-state">Sin lotes próximos a vencer en los próximos 30 días.</div>
          ) : (
            <div className="table-wrap">
              <table className="data-table">
                <thead>
                  <tr>
                    <th>Producto</th>
                    <th>Lote</th>
                    <th>Vencimiento</th>
                    <th>Estado</th>
                    <th style={{ textAlign: 'right' }}>Stock Lote</th>
                  </tr>
                </thead>
                <tbody>
                  {expiring.map((b) => {
                    const urgent = b.expired || (b.daysUntilExpiration !== null && b.daysUntilExpiration !== undefined && b.daysUntilExpiration <= 7);
                    return (
                      <tr key={b.batchId}>
                        <td>
                          <strong>{b.productName}</strong>
                          {b.productSku && <div className="mono" style={{ fontSize: 11, color: 'var(--ink-500)' }}>{b.productSku}</div>}
                        </td>
                        <td className="mono">{b.batchNumber}</td>
                        <td className="mono">{formatDate(b.expirationDate)}</td>
                        <td>
                          <span className={`badge ${urgent ? 'badge-red' : 'badge-amber'}`}>
                            {b.expired ? `Vencido (${Math.abs(b.daysUntilExpiration ?? 0)}d)` : `En ${b.daysUntilExpiration}d`}
                          </span>
                        </td>
                        <td className="mono" style={{ textAlign: 'right', fontWeight: 700 }}>
                          {b.currentQuantity}
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          )}
        </section>

        <section className="panel">
          <div className="panel-title">
            <span>Alertas de Stock Bajo</span>
            <button type="button" className="btn btn-secondary btn-sm" onClick={() => onNavigate('suppliers')}>
              Reabastecer XML
            </button>
          </div>

          {lowStock.length === 0 ? (
            <div className="empty-state">Todos los productos mantienen stock sobre el mínimo configurado.</div>
          ) : (
            <div className="table-wrap">
              <table className="data-table">
                <thead>
                  <tr>
                    <th>SKU</th>
                    <th>Producto</th>
                    <th style={{ textAlign: 'right' }}>Stock Actual</th>
                    <th style={{ textAlign: 'right' }}>Precio</th>
                  </tr>
                </thead>
                <tbody>
                  {lowStock.map((p) => (
                    <tr key={p.productId}>
                      <td className="mono">{p.sku}</td>
                      <td><strong>{p.name}</strong></td>
                      <td className="mono" style={{ textAlign: 'right' }}>
                        <span className="badge badge-red">{p.stockQuantity}</span>
                      </td>
                      <td className="mono" style={{ textAlign: 'right' }}>{formatClp(p.finalPrice)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>
      </div>
    </div>
  );
}
