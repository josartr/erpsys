import { useCallback, useEffect, useState } from 'react';
import { erpApi } from '../api/erpApi';
import type {
  AuthSession,
  CreateBarcodePayload,
  ExpiringBatch,
  Product,
  UnitType,
} from '../types/erp';
import { formatClp, formatDate } from '../utils/format';

interface Props {
  session: AuthSession;
  products: Product[];
  expiringBatches: ExpiringBatch[];
  onProductsChanged: () => void;
  onDemoCreateProduct?: (product: Product) => void;
  onDemoUpdateProduct?: (productId: number, updates: Partial<Product>) => void;
  onDemoDeleteProduct?: (productId: number) => void;
  onDemoCreateBatch?: (batch: ExpiringBatch) => void;
}

interface BarcodeDraft {
  barcode: string;
  packName: string;
  conversionFactor: string;
  overrideSalePrice: string;
  isPrimary: boolean;
}

export function ProductsCrudPanel({
  session,
  products,
  expiringBatches,
  onProductsChanged,
  onDemoCreateProduct,
  onDemoUpdateProduct,
  onDemoDeleteProduct,
  onDemoCreateBatch,
}: Props) {
  const [subTab, setSubTab] = useState<'catalog' | 'batches'>('catalog');
  const [search, setSearch] = useState('');
  const [expiringDays, setExpiringDays] = useState(30);
  const [liveExpiring, setLiveExpiring] = useState<ExpiringBatch[]>(expiringBatches);
  const [feedback, setFeedback] = useState<{ type: 'success' | 'error'; text: string } | null>(null);

  // Create / Edit Product Modal State
  const [modalMode, setModalMode] = useState<'create' | 'edit' | null>(null);
  const [editingProduct, setEditingProduct] = useState<Product | null>(null);
  const [sku, setSku] = useState('');
  const [pluCode, setPluCode] = useState('');
  const [name, setName] = useState('');
  const [description, setDescription] = useState('');
  const [unitType, setUnitType] = useState<UnitType>('UNIT');
  const [costPrice, setCostPrice] = useState('0');
  const [salePrice, setSalePrice] = useState('1000');
  const [stockQuantity, setStockQuantity] = useState('0');
  const [minStock, setMinStock] = useState('5');
  const [barcodes, setBarcodes] = useState<BarcodeDraft[]>([]);
  const [saving, setSaving] = useState(false);

  // Stock Adjust Modal State
  const [stockTarget, setStockTarget] = useState<Product | null>(null);
  const [newStockValue, setNewStockValue] = useState('');

  // Batch Modal State
  const [batchTarget, setBatchTarget] = useState<Product | null>(null);
  const [productBatches, setProductBatches] = useState<ExpiringBatch[]>([]);
  const [batchNumber, setBatchNumber] = useState('');
  const [batchExpDate, setBatchExpDate] = useState('');
  const [batchQty, setBatchQty] = useState('12');
  const [batchCost, setBatchCost] = useState('');

  const loadExpiring = useCallback(async (days: number) => {
    if (session.demoMode) {
      setLiveExpiring(
        expiringBatches.filter((b) => b.daysUntilExpiration == null || b.daysUntilExpiration <= days)
      );
      return;
    }
    try {
      const list = await erpApi.getExpiringBatches(days, session.token);
      setLiveExpiring(list);
    } catch {
      // keep existing
    }
  }, [session, expiringBatches]);

  useEffect(() => {
    loadExpiring(expiringDays);
  }, [expiringDays, loadExpiring]);

  // Deduplicate catalog by productId for clean CRUD listing
  const uniqueProducts = Array.from(
    new Map(products.map((p) => [p.productId, p])).values()
  ).filter((p) => {
    const q = search.trim().toLowerCase();
    if (!q) return true;
    return (
      p.name.toLowerCase().includes(q) ||
      (p.sku || '').toLowerCase().includes(q) ||
      (p.pluCode || '').toLowerCase().includes(q) ||
      (p.scannedCode || '').toLowerCase().includes(q)
    );
  });

  const openCreateModal = () => {
    setModalMode('create');
    setEditingProduct(null);
    setSku('');
    setPluCode('');
    setName('');
    setDescription('');
    setUnitType('UNIT');
    setCostPrice('650');
    setSalePrice('1190');
    setStockQuantity('24');
    setMinStock('6');
    setBarcodes([
      { barcode: '', packName: 'Unidad', conversionFactor: '1', overrideSalePrice: '', isPrimary: true },
    ]);
    setFeedback(null);
  };

  const openEditModal = (product: Product) => {
    setModalMode('edit');
    setEditingProduct(product);
    setSku(product.sku || '');
    setPluCode(product.pluCode || '');
    setName(product.name);
    setDescription('');
    setUnitType(product.unitType);
    setCostPrice(String(Math.round(product.unitSalePrice * 0.65)));
    setSalePrice(String(product.unitSalePrice));
    setStockQuantity(String(product.stockQuantity));
    setMinStock('5');
    setBarcodes([]);
    setFeedback(null);
  };

  const handleSaveProduct = async (e: React.FormEvent) => {
    e.preventDefault();
    setSaving(true);
    setFeedback(null);
    try {
      if (modalMode === 'create') {
        const cleanBarcodes: CreateBarcodePayload[] = barcodes
          .filter((b) => b.barcode.trim().length > 0)
          .map((b) => ({
            barcode: b.barcode.trim(),
            packName: b.packName.trim() || 'Unidad',
            conversionFactor: Number(b.conversionFactor) || 1,
            overrideSalePrice: b.overrideSalePrice.trim() ? Number(b.overrideSalePrice) : null,
            isPrimary: b.isPrimary,
          }));

        if (session.demoMode) {
          const newId = Date.now();
          const primaryCode = cleanBarcodes[0]?.barcode || pluCode.trim() || sku.trim() || `SKU-${newId}`;
          onDemoCreateProduct?.({
            productId: newId,
            sku: sku.trim() || `SKU-${newId}`,
            pluCode: pluCode.trim() || null,
            name: name.trim(),
            unitType,
            scannedCode: primaryCode,
            packName: cleanBarcodes[0]?.packName || (unitType === 'WEIGHT' ? 'Granel (Kg)' : 'Unidad'),
            conversionFactor: cleanBarcodes[0]?.conversionFactor || 1,
            unitSalePrice: Number(salePrice),
            finalPrice: cleanBarcodes[0]?.overrideSalePrice || Number(salePrice),
            stockQuantity: Number(stockQuantity),
          });
        } else {
          await erpApi.createProduct(
            {
              sku: sku.trim() || null,
              pluCode: pluCode.trim() || null,
              name: name.trim(),
              description: description.trim() || null,
              unitType,
              costPrice: Number(costPrice) || 0,
              salePrice: Number(salePrice),
              stockQuantity: Number(stockQuantity) || 0,
              minStock: Number(minStock) || 0,
              barcodes: cleanBarcodes,
            },
            session.token
          );
          onProductsChanged();
        }
        setFeedback({ type: 'success', text: `Producto "${name.trim()}" creado correctamente.` });
      } else if (modalMode === 'edit' && editingProduct) {
        if (session.demoMode) {
          onDemoUpdateProduct?.(editingProduct.productId, {
            name: name.trim(),
            unitType,
            unitSalePrice: Number(salePrice),
            finalPrice: Number(salePrice),
          });
        } else {
          await erpApi.updateProduct(
            editingProduct.productId,
            {
              name: name.trim(),
              description: description.trim() || null,
              unitType,
              costPrice: Number(costPrice) || 0,
              salePrice: Number(salePrice),
              minStock: Number(minStock) || 0,
            },
            session.token
          );
          onProductsChanged();
        }
        setFeedback({ type: 'success', text: `Producto "${name.trim()}" actualizado.` });
      }
      setModalMode(null);
    } catch (err) {
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : 'Error guardando producto' });
    } finally {
      setSaving(false);
    }
  };

  const handleSaveStock = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!stockTarget) return;
    setSaving(true);
    setFeedback(null);
    try {
      const qty = Number(newStockValue);
      if (Number.isNaN(qty) || qty < 0) throw new Error('Ingresa una cantidad de stock válida (>= 0).');
      if (session.demoMode) {
        onDemoUpdateProduct?.(stockTarget.productId, { stockQuantity: qty });
      } else {
        await erpApi.updateStock(stockTarget.productId, qty, session.token);
        onProductsChanged();
      }
      setFeedback({ type: 'success', text: `Stock de "${stockTarget.name}" actualizado a ${qty}.` });
      setStockTarget(null);
    } catch (err) {
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : 'Error actualizando stock' });
    } finally {
      setSaving(false);
    }
  };

  const handleDeactivate = async (product: Product) => {
    if (!window.confirm(`¿Desactivar el producto "${product.name}" del catálogo activo?`)) return;
    setFeedback(null);
    try {
      if (session.demoMode) {
        onDemoDeleteProduct?.(product.productId);
      } else {
        await erpApi.deleteProduct(product.productId, session.token);
        onProductsChanged();
      }
      setFeedback({ type: 'success', text: `Producto "${product.name}" desactivado.` });
    } catch (err) {
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : 'Error desactivando producto' });
    }
  };

  const openBatchesModal = async (product: Product) => {
    setBatchTarget(product);
    setBatchNumber(`LOTE-${new Date().toISOString().slice(0, 10).replace(/-/g, '')}-${Math.floor(Math.random() * 90 + 10)}`);
    const defaultExp = new Date();
    defaultExp.setDate(defaultExp.getDate() + 20);
    setBatchExpDate(defaultExp.toISOString().slice(0, 10));
    setBatchQty('12');
    setBatchCost(String(Math.round(product.unitSalePrice * 0.65)));

    if (session.demoMode) {
      setProductBatches(expiringBatches.filter((b) => b.productId === product.productId));
    } else {
      try {
        const list = await erpApi.getProductBatches(product.productId, session.token);
        setProductBatches(list);
      } catch {
        setProductBatches([]);
      }
    }
  };

  const handleCreateBatch = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!batchTarget) return;
    setSaving(true);
    setFeedback(null);
    try {
      const qty = Number(batchQty);
      const cost = batchCost.trim() ? Number(batchCost) : null;
      if (session.demoMode) {
        const exp = batchExpDate || null;
        const days = exp
          ? Math.round((new Date(`${exp}T00:00:00`).getTime() - new Date().setHours(0, 0, 0, 0)) / 86400000)
          : null;
        const created: ExpiringBatch = {
          batchId: Date.now(),
          productId: batchTarget.productId,
          productSku: batchTarget.sku,
          productName: batchTarget.name,
          batchNumber: batchNumber.trim(),
          expirationDate: exp,
          daysUntilExpiration: days,
          expired: days !== null && days < 0,
          initialQuantity: qty,
          currentQuantity: qty,
          costPrice: cost,
          receivedAt: new Date().toISOString(),
        };
        onDemoCreateBatch?.(created);
        setProductBatches((prev) => [...prev, created]);
      } else {
        const created = await erpApi.createBatch(
          {
            productId: batchTarget.productId,
            batchNumber: batchNumber.trim(),
            expirationDate: batchExpDate || null,
            quantity: qty,
            costPrice: cost,
          },
          session.token
        );
        setProductBatches((prev) => [...prev, created]);
        onProductsChanged();
        loadExpiring(expiringDays);
      }
      setFeedback({ type: 'success', text: `Lote ${batchNumber.trim()} (+${qty}) registrado en inventario FEFO.` });
    } catch (err) {
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : 'Error registrando lote' });
    } finally {
      setSaving(false);
    }
  };

  return (
    <div>
      <div className="page-header">
        <div>
          <h2>Gestión de Productos, Packs y Lotes (FEFO)</h2>
          <p className="page-subtitle">
            Catálogo comercial, códigos de barras múltiples / packs con precio especial y control de vencimientos por lote.
          </p>
        </div>
        <button type="button" className="btn btn-primary" onClick={openCreateModal}>
          + Nuevo Producto / Pack
        </button>
      </div>

      <div className="subtabs" role="tablist">
        <button
          type="button"
          className={`subtab ${subTab === 'catalog' ? 'active' : ''}`}
          onClick={() => setSubTab('catalog')}
        >
          Catálogo de Productos ({uniqueProducts.length})
        </button>
        <button
          type="button"
          className={`subtab ${subTab === 'batches' ? 'active' : ''}`}
          onClick={() => setSubTab('batches')}
        >
          Lotes por Vencer FEFO ({liveExpiring.length})
        </button>
      </div>

      {feedback && (
        <div className={`alert ${feedback.type === 'success' ? 'alert-success' : 'alert-error'}`}>
          {feedback.text}
        </div>
      )}

      {subTab === 'catalog' && (
        <section className="panel">
          <div className="toolbar">
            <div style={{ flex: 1, maxWidth: 380 }}>
              <input
                type="search"
                placeholder="Buscar por nombre, SKU, código de barras o PLU..."
                value={search}
                onChange={(e) => setSearch(e.target.value)}
              />
            </div>
            <span className="badge badge-hero">{uniqueProducts.length} productos activos</span>
          </div>

          <div className="table-wrap">
            <table className="data-table">
              <thead>
                <tr>
                  <th>SKU / Código</th>
                  <th>Producto</th>
                  <th>Tipo</th>
                  <th style={{ textAlign: 'right' }}>PVP Unitario</th>
                  <th style={{ textAlign: 'right' }}>Stock</th>
                  <th style={{ textAlign: 'right' }}>Acciones</th>
                </tr>
              </thead>
              <tbody>
                {uniqueProducts.map((p) => (
                  <tr key={p.productId}>
                    <td>
                      <div className="mono" style={{ fontWeight: 600 }}>{p.sku || '—'}</div>
                      <div className="mono" style={{ fontSize: 11, color: 'var(--ink-500)' }}>
                        {p.pluCode ? `PLU ${p.pluCode}` : p.scannedCode}
                      </div>
                    </td>
                    <td><strong>{p.name}</strong></td>
                    <td>
                      <span className={`badge ${p.unitType === 'WEIGHT' ? 'badge-amber' : 'badge-slate'}`}>
                        {p.unitType === 'WEIGHT' ? 'Granel (Kg)' : 'Unidad'}
                      </span>
                    </td>
                    <td className="mono" style={{ textAlign: 'right', fontWeight: 700, color: 'var(--hero)' }}>
                      {formatClp(p.unitSalePrice)}
                    </td>
                    <td className="mono" style={{ textAlign: 'right' }}>
                      <span className={`badge ${p.stockQuantity <= 10 ? 'badge-red' : 'badge-green'}`}>
                        {p.stockQuantity}
                      </span>
                    </td>
                    <td style={{ textAlign: 'right' }}>
                      <div className="toolbar-group" style={{ justifyContent: 'flex-end' }}>
                        <button type="button" className="btn btn-secondary btn-sm" onClick={() => openEditModal(p)}>
                          Editar
                        </button>
                        <button
                          type="button"
                          className="btn btn-secondary btn-sm"
                          onClick={() => {
                            setStockTarget(p);
                            setNewStockValue(String(p.stockQuantity));
                          }}
                        >
                          Stock
                        </button>
                        <button type="button" className="btn btn-secondary btn-sm" onClick={() => openBatchesModal(p)}>
                          Lotes FEFO
                        </button>
                        <button type="button" className="btn btn-danger-soft btn-sm" onClick={() => handleDeactivate(p)}>
                          Desactivar
                        </button>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </section>
      )}

      {subTab === 'batches' && (
        <section className="panel">
          <div className="toolbar">
            <div className="toolbar-group">
              <label htmlFor="expiring-days" style={{ fontSize: 13, fontWeight: 600 }}>Ventana de alerta:</label>
              <select
                id="expiring-days"
                style={{ width: 180 }}
                value={expiringDays}
                onChange={(e) => setExpiringDays(Number(e.target.value))}
              >
                <option value={7}>Próximos 7 días</option>
                <option value={15}>Próximos 15 días</option>
                <option value={30}>Próximos 30 días</option>
                <option value={60}>Próximos 60 días</option>
                <option value={180}>Próximos 180 días</option>
              </select>
            </div>
            <span className="badge badge-amber">Descuento automático FEFO activo en ventas POS</span>
          </div>

          {liveExpiring.length === 0 ? (
            <div className="empty-state">No hay lotes con stock próximos a vencer en {expiringDays} días.</div>
          ) : (
            <div className="table-wrap">
              <table className="data-table">
                <thead>
                  <tr>
                    <th>Producto</th>
                    <th>N° Lote</th>
                    <th>Fecha Vencimiento</th>
                    <th>Estado</th>
                    <th style={{ textAlign: 'right' }}>Inicial</th>
                    <th style={{ textAlign: 'right' }}>Disponible</th>
                    <th style={{ textAlign: 'right' }}>Costo Unit.</th>
                  </tr>
                </thead>
                <tbody>
                  {liveExpiring.map((b) => {
                    const urgent = b.expired || (b.daysUntilExpiration != null && b.daysUntilExpiration <= 7);
                    return (
                      <tr key={b.batchId}>
                        <td>
                          <strong>{b.productName}</strong>
                          {b.productSku && <div className="mono" style={{ fontSize: 11, color: 'var(--ink-500)' }}>{b.productSku}</div>}
                        </td>
                        <td className="mono" style={{ fontWeight: 600 }}>{b.batchNumber}</td>
                        <td className="mono">{formatDate(b.expirationDate)}</td>
                        <td>
                          <span className={`badge ${urgent ? 'badge-red' : 'badge-amber'}`}>
                            {b.expired
                              ? `Vencido hace ${Math.abs(b.daysUntilExpiration ?? 0)}d`
                              : `Vence en ${b.daysUntilExpiration} día(s)`}
                          </span>
                        </td>
                        <td className="mono" style={{ textAlign: 'right' }}>{b.initialQuantity}</td>
                        <td className="mono" style={{ textAlign: 'right', fontWeight: 700 }}>{b.currentQuantity}</td>
                        <td className="mono" style={{ textAlign: 'right' }}>
                          {b.costPrice != null ? formatClp(b.costPrice) : '—'}
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          )}
        </section>
      )}

      {/* Modal Crear / Editar Producto */}
      {modalMode && (
        <div className="modal-backdrop" role="dialog" aria-modal="true">
          <div className="modal-card modal-wide">
            <div className="modal-header">
              <h3>{modalMode === 'create' ? 'Nuevo Producto y Packs' : `Editar Producto — ${editingProduct?.name}`}</h3>
              <button type="button" className="btn btn-secondary btn-sm" onClick={() => setModalMode(null)}>Cerrar</button>
            </div>

            <form onSubmit={handleSaveProduct}>
              <div className="form-grid">
                <div className="field" style={{ gridColumn: '1 / -1' }}>
                  <label htmlFor="prod-name">Nombre del Producto *</label>
                  <input id="prod-name" type="text" required value={name} onChange={(e) => setName(e.target.value)} placeholder="Ej: Bebida Naranja 1.5L" />
                </div>
                {modalMode === 'create' && (
                  <>
                    <div className="field">
                      <label htmlFor="prod-sku">SKU</label>
                      <input id="prod-sku" type="text" value={sku} onChange={(e) => setSku(e.target.value)} placeholder="Ej: BEB-NAR-15L" />
                    </div>
                    <div className="field">
                      <label htmlFor="prod-plu">Código PLU (para granel)</label>
                      <input id="prod-plu" type="text" value={pluCode} onChange={(e) => setPluCode(e.target.value)} placeholder="Ej: 105" />
                    </div>
                  </>
                )}
                <div className="field">
                  <label htmlFor="prod-unit">Tipo de Unidad</label>
                  <select id="prod-unit" value={unitType} onChange={(e) => setUnitType(e.target.value as UnitType)}>
                    <option value="UNIT">Unidad (UNIT)</option>
                    <option value="WEIGHT">A Granel / Kg (WEIGHT)</option>
                  </select>
                </div>
                <div className="field">
                  <label htmlFor="prod-sale-price">Precio de Venta CLP (c/IVA) *</label>
                  <input id="prod-sale-price" type="number" min="0" step="1" required value={salePrice} onChange={(e) => setSalePrice(e.target.value)} />
                </div>
                <div className="field">
                  <label htmlFor="prod-cost">Costo Unitario CLP</label>
                  <input id="prod-cost" type="number" min="0" step="1" value={costPrice} onChange={(e) => setCostPrice(e.target.value)} />
                </div>
                <div className="field">
                  <label htmlFor="prod-min-stock">Stock Mínimo (alerta)</label>
                  <input id="prod-min-stock" type="number" min="0" step="0.1" value={minStock} onChange={(e) => setMinStock(e.target.value)} />
                </div>
                {modalMode === 'create' && (
                  <div className="field">
                    <label htmlFor="prod-stock">Stock Inicial</label>
                    <input id="prod-stock" type="number" min="0" step="0.1" value={stockQuantity} onChange={(e) => setStockQuantity(e.target.value)} />
                  </div>
                )}
              </div>

              {modalMode === 'create' && (
                <div style={{ marginTop: 14, paddingTop: 14, borderTop: '1px solid var(--border)' }}>
                  <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 10 }}>
                    <strong style={{ fontSize: 13 }}>Códigos de Barras y Packs (ej. Unidad y Pack 6)</strong>
                    <button
                      type="button"
                      className="btn btn-secondary btn-sm"
                      onClick={() =>
                        setBarcodes((prev) => [
                          ...prev,
                          { barcode: '', packName: 'Pack 6', conversionFactor: '6', overrideSalePrice: '', isPrimary: false },
                        ])
                      }
                    >
                      + Agregar Pack / Barcode
                    </button>
                  </div>

                  {barcodes.map((b, idx) => (
                    <div key={idx} className="form-grid-3" style={{ background: 'var(--surface-muted)', padding: 10, borderRadius: 8, marginBottom: 8 }}>
                      <div className="field">
                        <label>Código EAN / Barcode</label>
                        <input
                          type="text"
                          value={b.barcode}
                          placeholder="7801610009999"
                          onChange={(e) =>
                            setBarcodes((prev) => prev.map((x, i) => (i === idx ? { ...x, barcode: e.target.value } : x)))
                          }
                        />
                      </div>
                      <div className="field">
                        <label>Nombre Pack</label>
                        <input
                          type="text"
                          value={b.packName}
                          placeholder="Unidad / Pack 6"
                          onChange={(e) =>
                            setBarcodes((prev) => prev.map((x, i) => (i === idx ? { ...x, packName: e.target.value } : x)))
                          }
                        />
                      </div>
                      <div className="field">
                        <label>Factor Conversión</label>
                        <input
                          type="number"
                          min="0.001"
                          step="0.001"
                          value={b.conversionFactor}
                          onChange={(e) =>
                            setBarcodes((prev) => prev.map((x, i) => (i === idx ? { ...x, conversionFactor: e.target.value } : x)))
                          }
                        />
                      </div>
                      <div className="field">
                        <label>Precio Especial Pack (opcional)</label>
                        <input
                          type="number"
                          min="0"
                          step="1"
                          placeholder="Auto si vacío"
                          value={b.overrideSalePrice}
                          onChange={(e) =>
                            setBarcodes((prev) => prev.map((x, i) => (i === idx ? { ...x, overrideSalePrice: e.target.value } : x)))
                          }
                        />
                      </div>
                      <div className="field" style={{ display: 'flex', alignItems: 'flex-end' }}>
                        {barcodes.length > 1 && (
                          <button
                            type="button"
                            className="btn btn-danger-soft btn-sm"
                            onClick={() => setBarcodes((prev) => prev.filter((_, i) => i !== idx))}
                          >
                            Quitar
                          </button>
                        )}
                      </div>
                    </div>
                  ))}
                </div>
              )}

              <div className="modal-actions">
                <button type="button" className="btn btn-secondary" onClick={() => setModalMode(null)}>Cancelar</button>
                <button type="submit" className="btn btn-primary" disabled={saving}>
                  {saving ? 'Guardando...' : modalMode === 'create' ? 'Crear Producto' : 'Guardar Cambios'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* Modal Ajuste de Stock */}
      {stockTarget && (
        <div className="modal-backdrop" role="dialog" aria-modal="true">
          <div className="modal-card">
            <div className="modal-header">
              <h3>Ajustar Stock — {stockTarget.name}</h3>
              <button type="button" className="btn btn-secondary btn-sm" onClick={() => setStockTarget(null)}>Cerrar</button>
            </div>
            <form onSubmit={handleSaveStock}>
              <div className="field">
                <label htmlFor="stock-qty-input">Stock disponible ({stockTarget.unitType === 'WEIGHT' ? 'Kg' : 'Unidades'})</label>
                <input
                  id="stock-qty-input"
                  type="number"
                  min="0"
                  step={stockTarget.unitType === 'WEIGHT' ? '0.001' : '1'}
                  required
                  value={newStockValue}
                  onChange={(e) => setNewStockValue(e.target.value)}
                />
              </div>
              <div className="modal-actions">
                <button type="button" className="btn btn-secondary" onClick={() => setStockTarget(null)}>Cancelar</button>
                <button type="submit" className="btn btn-primary" disabled={saving}>
                  {saving ? 'Actualizando...' : 'Guardar Stock'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* Modal Lotes FEFO por Producto */}
      {batchTarget && (
        <div className="modal-backdrop" role="dialog" aria-modal="true">
          <div className="modal-card modal-wide">
            <div className="modal-header">
              <h3>Lotes FEFO — {batchTarget.name}</h3>
              <button type="button" className="btn btn-secondary btn-sm" onClick={() => setBatchTarget(null)}>Cerrar</button>
            </div>

            <form onSubmit={handleCreateBatch} style={{ background: 'var(--surface-muted)', padding: 14, borderRadius: 10, marginBottom: 16 }}>
              <strong style={{ display: 'block', marginBottom: 10, fontSize: 13 }}>Registrar Nuevo Lote con Vencimiento</strong>
              <div className="form-grid">
                <div className="field">
                  <label htmlFor="batch-num">N° Lote *</label>
                  <input id="batch-num" type="text" required value={batchNumber} onChange={(e) => setBatchNumber(e.target.value)} />
                </div>
                <div className="field">
                  <label htmlFor="batch-exp">Fecha Vencimiento</label>
                  <input id="batch-exp" type="date" value={batchExpDate} onChange={(e) => setBatchExpDate(e.target.value)} />
                </div>
                <div className="field">
                  <label htmlFor="batch-qty">Cantidad a Ingresar *</label>
                  <input id="batch-qty" type="number" min="0.001" step="0.001" required value={batchQty} onChange={(e) => setBatchQty(e.target.value)} />
                </div>
                <div className="field">
                  <label htmlFor="batch-cost">Costo Unitario CLP</label>
                  <input id="batch-cost" type="number" min="0" step="1" value={batchCost} onChange={(e) => setBatchCost(e.target.value)} />
                </div>
              </div>
              <div style={{ display: 'flex', justifyContent: 'flex-end' }}>
                <button type="submit" className="btn btn-primary btn-sm" disabled={saving}>
                  {saving ? 'Registrando...' : '+ Ingresar Lote y Sumar Stock'}
                </button>
              </div>
            </form>

            {productBatches.length === 0 ? (
              <div className="empty-state">Este producto no tiene lotes registrados todavía.</div>
            ) : (
              <div className="table-wrap">
                <table className="data-table">
                  <thead>
                    <tr>
                      <th>Lote</th>
                      <th>Vencimiento</th>
                      <th style={{ textAlign: 'right' }}>Inicial</th>
                      <th style={{ textAlign: 'right' }}>Disponible</th>
                      <th style={{ textAlign: 'right' }}>Costo</th>
                    </tr>
                  </thead>
                  <tbody>
                    {productBatches.map((b) => (
                      <tr key={b.batchId}>
                        <td className="mono" style={{ fontWeight: 600 }}>{b.batchNumber}</td>
                        <td className="mono">{formatDate(b.expirationDate)}</td>
                        <td className="mono" style={{ textAlign: 'right' }}>{b.initialQuantity}</td>
                        <td className="mono" style={{ textAlign: 'right', fontWeight: 700 }}>{b.currentQuantity}</td>
                        <td className="mono" style={{ textAlign: 'right' }}>
                          {b.costPrice != null ? formatClp(b.costPrice) : '—'}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </div>
        </div>
      )}
    </div>
  );
}
