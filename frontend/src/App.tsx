import { useCallback, useEffect, useMemo, useState } from 'react';
import { erpApi } from './api/erpApi';
import { ErpDashboard } from './components/ErpDashboard';
import { ProductsCrudPanel } from './components/ProductsCrudPanel';
import { SalesHistoryPanel } from './components/SalesHistoryPanel';
import { ShiftControlBar } from './components/ShiftControlBar';
import { SiiDocumentPreview } from './components/SiiDocumentPreview';
import { SuppliersMarginsPanel } from './components/SuppliersMarginsPanel';
import {
  DEMO_CAF,
  DEMO_CASH_REGISTERS,
  DEMO_EXPIRING_BATCHES,
  DEMO_INITIAL_SHIFT,
  DEMO_PRODUCTS,
  DEMO_SALES,
} from './data/demoData';
import type {
  AuthSession,
  CafRange,
  CartItem,
  CashRegister,
  CashShift,
  DteType,
  EmittedDocument,
  ErpOverview,
  ExpiringBatch,
  PaymentMethod,
  Product,
  SaleRecord,
} from './types/erp';
import { buildMockXml, formatClp } from './utils/format';

type AppTab = 'dashboard' | 'pos' | 'sales' | 'products' | 'suppliers' | 'dte' | 'caf';

export default function App() {
  const [session, setSession] = useState<AuthSession | null>(null);
  const [email, setEmail] = useState('admin@minimarket.cl');
  const [password, setPassword] = useState('admin123');
  const [loginError, setLoginError] = useState<string | null>(null);

  const [activeTab, setActiveTab] = useState<AppTab>('dashboard');
  const [products, setProducts] = useState<Product[]>(DEMO_PRODUCTS);
  const [cafRanges, setCafRanges] = useState<CafRange[]>(DEMO_CAF);
  const [registers, setRegisters] = useState<CashRegister[]>(DEMO_CASH_REGISTERS);
  const [currentShift, setCurrentShift] = useState<CashShift | null>(null);
  const [sales, setSales] = useState<SaleRecord[]>(DEMO_SALES);
  const [expiringBatches, setExpiringBatches] = useState<ExpiringBatch[]>(DEMO_EXPIRING_BATCHES);
  const [overview, setOverview] = useState<ErpOverview | null>(null);
  const [overviewLoading, setOverviewLoading] = useState(false);
  const [overviewError, setOverviewError] = useState<string | null>(null);
  const [salesLoading, setSalesLoading] = useState(false);

  // POS Cart & Billing State
  const [scanCode, setScanCode] = useState('');
  const [cart, setCart] = useState<CartItem[]>([
    { product: DEMO_PRODUCTS[1], quantity: 1 },
    { product: DEMO_PRODUCTS[2], quantity: 1.5 },
  ]);
  const [paymentMethod, setPaymentMethod] = useState<PaymentMethod>('CASH');
  const [dteType, setDteType] = useState<39 | 33>(39);
  const [rutReceptor, setRutReceptor] = useState('77112233-4');
  const [razonSocialReceptor, setRazonSocialReceptor] = useState('COMERCIAL CLIENTE SPA');
  const [giroReceptor, setGiroReceptor] = useState('COMERCIO AL POR MAYOR');
  const [feedback, setFeedback] = useState<string | null>(null);
  const [processing, setProcessing] = useState(false);
  const [demoFolioCounter, setDemoFolioCounter] = useState({ 39: 3, 33: 2 });
  const [lastDocument, setLastDocument] = useState<EmittedDocument | null>(null);

  // New CAF form state (ADMIN)
  const [newCafType, setNewCafType] = useState<number>(39);
  const [newCafStart, setNewCafStart] = useState('5001');
  const [newCafEnd, setNewCafEnd] = useState('10000');
  const [newCafEnv, setNewCafEnv] = useState('CERTIFICACION');
  const [cafFeedback, setCafFeedback] = useState<{ type: 'success' | 'error'; text: string } | null>(null);

  // Computed live overview when running in Demo Mode
  const demoOverview: ErpOverview | null = useMemo(() => {
    if (!session?.demoMode) return null;
    const uniqueProds = Array.from(new Map(products.map((p) => [p.productId, p])).values());
    const activeSales = sales.filter((s) => s.status !== 'CANCELLED');
    const byPayment: Record<string, number> = {};
    let totalNet = 0;
    let totalTax = 0;
    let totalGross = 0;
    for (const s of activeSales) {
      totalNet += s.subtotalNet;
      totalTax += s.taxTotal;
      totalGross += s.totalAmount;
      byPayment[s.paymentMethod] = (byPayment[s.paymentMethod] || 0) + s.totalAmount;
    }

    const unitCount = uniqueProds.filter((p) => p.unitType === 'UNIT').length;
    const weightCount = uniqueProds.filter((p) => p.unitType === 'WEIGHT').length;
    const totalStockUnits = uniqueProds.reduce((sum, p) => sum + p.stockQuantity, 0);
    const estimatedInventoryValue = uniqueProds.reduce((sum, p) => sum + p.stockQuantity * p.unitSalePrice, 0);
    const lowStockAlerts = uniqueProds.filter((p) => p.stockQuantity <= 10);

    return {
      profile: {
        id: session.userId,
        email: session.email,
        username: session.username,
        fullName: session.fullName,
        role: session.role,
        isActive: true,
      },
      inventorySummary: {
        requestedByUserId: session.userId,
        totalAvailableProducts: uniqueProds.length,
        unitProductsCount: unitCount,
        weightProductsCount: weightCount,
        totalStockUnits,
        estimatedInventoryValue,
      },
      lowStockAlerts,
      expiringBatches,
      dailySalesSummary: {
        totalSalesCount: activeSales.length,
        totalNetAmount: totalNet,
        totalTaxAmount: totalTax,
        totalGrossAmount: totalGross,
        totalsByPaymentMethod: byPayment,
      },
      cafFolios: cafRanges,
    };
  }, [session, products, sales, expiringBatches, cafRanges]);

  const loadSales = useCallback(async (sess: AuthSession) => {
    if (sess.demoMode) return;
    setSalesLoading(true);
    try {
      const list = sess.role === 'ADMIN'
        ? await erpApi.getAllSales(sess.token)
        : await erpApi.getMySales(sess.token);
      setSales(list);
    } catch {
      // keep existing
    } finally {
      setSalesLoading(false);
    }
  }, []);

  const loadOverview = useCallback(async (sess: AuthSession) => {
    if (sess.demoMode || sess.role !== 'ADMIN') return;
    setOverviewLoading(true);
    setOverviewError(null);
    try {
      const data = await erpApi.getErpOverview(sess.token);
      setOverview(data);
      if (data.cafFolios) setCafRanges(data.cafFolios);
      if (data.expiringBatches) setExpiringBatches(data.expiringBatches);
    } catch (err) {
      setOverviewError(err instanceof Error ? err.message : 'Error consultando /api/bff/erp-overview');
    } finally {
      setOverviewLoading(false);
    }
  }, []);

  const loadBackendData = useCallback(async (sess: AuthSession) => {
    if (sess.demoMode) {
      setProducts(DEMO_PRODUCTS);
      setCafRanges(DEMO_CAF);
      setRegisters(DEMO_CASH_REGISTERS);
      setCurrentShift(DEMO_INITIAL_SHIFT);
      setSales(DEMO_SALES);
      setExpiringBatches(DEMO_EXPIRING_BATCHES);
      return;
    }

    try {
      const [prods, regs] = await Promise.all([
        sess.role === 'ADMIN' ? erpApi.getAllProducts(sess.token) : erpApi.getAvailableProducts(sess.token),
        erpApi.getCashRegisters(sess.token),
      ]);
      if (prods.length > 0) setProducts(prods);
      if (regs.length > 0) setRegisters(regs);
    } catch {
      // keep current state if backend unavailable
    }

    try {
      const shift = await erpApi.getCurrentShift(sess.token);
      setCurrentShift(shift);
    } catch {
      setCurrentShift(null);
    }

    await loadSales(sess);
    if (sess.role === 'ADMIN') {
      await loadOverview(sess);
    }
  }, [loadOverview, loadSales]);

  useEffect(() => {
    if (session) {
      loadBackendData(session);
    }
  }, [session, loadBackendData]);

  const handleLogin = async (e: React.FormEvent) => {
    e.preventDefault();
    setLoginError(null);
    try {
      const auth = await erpApi.login(email, password);
      setSession(auth);
      setActiveTab(auth.role === 'ADMIN' ? 'dashboard' : 'pos');
    } catch (err) {
      setLoginError(
        (err instanceof Error ? err.message : 'Error de autenticación') +
          ' — ¿El backend está corriendo en :8080? Puedes usar "Entrar en Modo Demo" para explorar todos los módulos ERP.'
      );
    }
  };

  const enterDemoMode = () => {
    const demoSession: AuthSession = {
      token: 'demo-jwt',
      userId: 1,
      email: 'admin@minimarket.cl',
      username: 'admin',
      fullName: 'Administrador Minimarket (Demo)',
      role: 'ADMIN',
      demoMode: true,
    };
    setSession(demoSession);
    setActiveTab('dashboard');
  };

  const addToCart = (product: Product) => {
    setCart((prev) => {
      const idx = prev.findIndex((c) => c.product.scannedCode === product.scannedCode);
      if (idx >= 0) {
        const next = [...prev];
        const step = product.unitType === 'WEIGHT' ? 0.5 : 1;
        next[idx] = { ...next[idx], quantity: Number((next[idx].quantity + step).toFixed(3)) };
        return next;
      }
      return [...prev, { product, quantity: 1 }];
    });
  };

  const handleScanSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    const code = scanCode.trim();
    if (!code || !session) return;
    setFeedback(null);

    const localMatch = products.find((p) => p.scannedCode === code || p.pluCode === code || p.sku === code);
    if (session.demoMode || localMatch) {
      if (localMatch) {
        addToCart(localMatch);
        setScanCode('');
        return;
      }
    }
    try {
      const scanned = await erpApi.scanProduct(code, session.token);
      addToCart(scanned);
      setScanCode('');
    } catch (err) {
      setFeedback(err instanceof Error ? err.message : `Código ${code} no encontrado`);
    }
  };

  const totalGross = cart.reduce((sum, item) => sum + item.product.finalPrice * item.quantity, 0);
  const totalNet = totalGross / 1.19;
  const totalTax = totalGross - totalNet;

  const handleCheckout = async () => {
    if (!session || cart.length === 0) return;
    if (!currentShift) {
      setFeedback('Debes abrir un turno de caja antes de registrar una venta.');
      return;
    }
    if (dteType === 33 && (!rutReceptor.trim() || !razonSocialReceptor.trim())) {
      setFeedback('Para Factura Electrónica (DTE 33) el RUT y Razón Social del receptor son obligatorios.');
      return;
    }

    setProcessing(true);
    setFeedback(null);

    try {
      const saleItems = cart.map((c) => ({
        name: c.product.name,
        quantity: c.quantity,
        unitType: c.product.unitType,
        unitPrice: c.product.finalPrice,
        lineTotal: c.product.finalPrice * c.quantity,
      }));

      if (session.demoMode) {
        const nextFolio = demoFolioCounter[dteType];
        setDemoFolioCounter((prev) => ({ ...prev, [dteType]: prev[dteType] + 1 }));
        const saleId = Date.now();
        const nowIso = new Date().toISOString();
        const saleNumber = `VTA-${nowIso.slice(0, 10).replace(/-/g, '')}-${String(nextFolio).padStart(4, '0')}`;
        const trackId = `SII-MOCK-${dteType}-${nextFolio}-DEMO`;

        const baseDoc = {
          saleId,
          saleNumber,
          dteType: dteType as DteType,
          folio: nextFolio,
          siiTrackId: trackId,
          siiStatus: 'ACCEPTED',
          paymentMethod,
          emittedAt: nowIso,
          rutEmisor: '76.123.456-7',
          razonSocialEmisor: 'MINIMARKET ERP CHILE SPA',
          giroEmisor: 'VENTA AL POR MENOR DE ALIMENTOS Y BEBIDAS',
          dirEmisor: 'AV. PROVIDENCIA 1234',
          cmnaEmisor: 'PROVIDENCIA',
          rutReceptor: dteType === 33 ? rutReceptor.trim() : '66.666.666-6',
          razonSocialReceptor: dteType === 33 ? razonSocialReceptor.trim() : 'CONSUMIDOR FINAL',
          giroReceptor: dteType === 33 ? giroReceptor.trim() : undefined,
          subtotalNet: totalNet,
          taxTotal: totalTax,
          totalAmount: totalGross,
          items: saleItems,
        };

        const newSaleRecord: SaleRecord = {
          id: saleId,
          cashShiftId: currentShift.id,
          userId: session.userId,
          saleNumber,
          subtotalNet: Math.round(totalNet),
          taxTotal: Math.round(totalTax),
          totalAmount: Math.round(totalGross),
          paymentMethod,
          siiDteType: dteType,
          siiFolio: nextFolio,
          siiTrackId: trackId,
          siiStatus: 'ACCEPTED',
          status: 'COMPLETED',
          createdAt: nowIso,
          items: cart.map((c, idx) => ({
            id: idx + 1,
            productId: c.product.productId,
            barcodeScanned: c.product.scannedCode,
            productName: c.product.name,
            unitType: c.product.unitType,
            quantity: c.quantity,
            conversionFactor: c.product.conversionFactor,
            unitPrice: c.product.finalPrice,
            discountAmount: 0,
            taxAmount: Math.round((c.product.finalPrice * c.quantity) - (c.product.finalPrice * c.quantity) / 1.19),
            lineTotal: Math.round(c.product.finalPrice * c.quantity),
          })),
        };

        // Deduct demo stock & update CAF
        setProducts((prev) =>
          prev.map((p) => {
            const deducted = cart
              .filter((c) => c.product.productId === p.productId)
              .reduce((s, c) => s + c.quantity * c.product.conversionFactor, 0);
            return deducted > 0 ? { ...p, stockQuantity: Math.max(0, Number((p.stockQuantity - deducted).toFixed(3))) } : p;
          })
        );
        setCafRanges((prev) =>
          prev.map((c) =>
            c.dteType === dteType
              ? { ...c, currentFolio: nextFolio, remainingFolios: Math.max(0, c.remainingFolios - 1) }
              : c
          )
        );
        setSales((prev) => [newSaleRecord, ...prev]);
        setLastDocument({ ...baseDoc, xmlContent: buildMockXml(baseDoc) });
        setCart([]);
        setActiveTab('dte');
      } else {
        const created = await erpApi.createSale(
          {
            cashShiftId: currentShift.id,
            paymentMethod,
            dteType,
            rutReceptor: dteType === 33 ? rutReceptor.trim() : undefined,
            razonSocialReceptor: dteType === 33 ? razonSocialReceptor.trim() : undefined,
            items: cart.map((c) => ({
              productId: c.product.productId,
              barcodeScanned: c.product.scannedCode,
              productName: c.product.name,
              unitType: c.product.unitType,
              quantity: c.quantity,
              conversionFactor: c.product.conversionFactor,
              unitPrice: c.product.finalPrice,
              discountAmount: 0,
            })),
          },
          session.token
        );
        const xmlContent = await erpApi.getDteXmlBySale(created.id, session.token);
        setLastDocument({
          saleId: created.id,
          saleNumber: created.saleNumber,
          dteType: created.siiDteType,
          folio: created.siiFolio,
          siiTrackId: created.siiTrackId,
          siiStatus: created.siiStatus,
          paymentMethod,
          emittedAt: created.createdAt || new Date().toISOString(),
          rutEmisor: '76.123.456-7',
          razonSocialEmisor: 'MINIMARKET ERP CHILE SPA',
          giroEmisor: 'VENTA AL POR MENOR DE ALIMENTOS Y BEBIDAS',
          dirEmisor: 'AV. PROVIDENCIA 1234',
          cmnaEmisor: 'PROVIDENCIA',
          rutReceptor: dteType === 33 ? rutReceptor.trim() : '66.666.666-6',
          razonSocialReceptor: dteType === 33 ? razonSocialReceptor.trim() : 'CONSUMIDOR FINAL',
          giroReceptor: dteType === 33 ? giroReceptor.trim() : undefined,
          subtotalNet: created.subtotalNet,
          taxTotal: created.taxTotal,
          totalAmount: created.totalAmount,
          items: saleItems,
          xmlContent,
        });
        setCart([]);
        await loadBackendData(session);
        setActiveTab('dte');
      }
    } catch (err) {
      setFeedback(err instanceof Error ? err.message : 'Error al emitir venta/DTE');
    } finally {
      setProcessing(false);
    }
  };

  const handleLoadCafRange = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!session) return;
    setCafFeedback(null);
    try {
      const start = Number(newCafStart);
      const end = Number(newCafEnd);
      if (session.demoMode) {
        const names: Record<number, string> = {
          39: 'Boleta Electrónica',
          33: 'Factura Electrónica',
          61: 'Nota de Crédito Electrónica',
        };
        const added: CafRange = {
          id: Date.now(),
          dteType: newCafType,
          dteTypeName: names[newCafType] || `DTE ${newCafType}`,
          rangeStart: start,
          rangeEnd: end,
          currentFolio: start - 1,
          remainingFolios: end - start + 1,
          environment: newCafEnv,
          active: true,
        };
        setCafRanges((prev) => [...prev, added]);
      } else {
        await erpApi.loadCafRange(
          { dteType: newCafType, rangeStart: start, rangeEnd: end, environment: newCafEnv },
          session.token
        );
        const updatedCaf = await erpApi.getCafFolios(session.token);
        setCafRanges(updatedCaf);
      }
      setCafFeedback({ type: 'success', text: `Rango CAF DTE ${newCafType} (${start} - ${end}) cargado correctamente.` });
    } catch (err) {
      setCafFeedback({ type: 'error', text: err instanceof Error ? err.message : 'Error cargando rango CAF' });
    }
  };

  if (!session) {
    return (
      <main className="login-shell">
        <div className="login-card">
          <div className="brand" style={{ marginBottom: 22 }}>
            <div className="brand-mark">M</div>
            <div>
              <h1>Minimarket ERP &amp; POS</h1>
              <div className="brand-sub">Facturación Electrónica SII Chile · Microservicios</div>
            </div>
          </div>

          {loginError && <div className="alert alert-error">{loginError}</div>}

          <form onSubmit={handleLogin}>
            <div className="field" style={{ marginBottom: 12 }}>
              <label htmlFor="login-email">Correo electrónico</label>
              <input id="login-email" type="email" value={email} onChange={(e) => setEmail(e.target.value)} required />
            </div>
            <div className="field" style={{ marginBottom: 18 }}>
              <label htmlFor="login-pass">Contraseña</label>
              <input id="login-pass" type="password" value={password} onChange={(e) => setPassword(e.target.value)} required />
            </div>
            <button type="submit" className="btn btn-primary" style={{ width: '100%', padding: '11px', marginBottom: 10 }}>
              Ingresar al Backend (:8080)
            </button>
          </form>

          <button type="button" className="btn btn-secondary" style={{ width: '100%' }} onClick={enterDemoMode}>
            Entrar en Modo Demo Interactivo
          </button>
        </div>
      </main>
    );
  }

  return (
    <div>
      <header className="app-header">
        <div className="brand">
          <div className="brand-mark">M</div>
          <div>
            <h1>Minimarket ERP Chile</h1>
            <div className="brand-sub">{session.demoMode ? 'Modo Demo Interactivo' : 'Gateway :8080 · SII Chile'}</div>
          </div>
        </div>

        <nav className="nav-tabs" aria-label="Módulos del ERP">
          {session.role === 'ADMIN' && (
            <button
              type="button"
              className={`nav-tab ${activeTab === 'dashboard' ? 'active' : ''}`}
              onClick={() => setActiveTab('dashboard')}
            >
              Dashboard
            </button>
          )}
          <button
            type="button"
            className={`nav-tab ${activeTab === 'pos' ? 'active' : ''}`}
            onClick={() => setActiveTab('pos')}
          >
            Caja POS
          </button>
          <button
            type="button"
            className={`nav-tab ${activeTab === 'sales' ? 'active' : ''}`}
            onClick={() => setActiveTab('sales')}
          >
            Historial Ventas
          </button>
          {session.role === 'ADMIN' && (
            <>
              <button
                type="button"
                className={`nav-tab ${activeTab === 'products' ? 'active' : ''}`}
                onClick={() => setActiveTab('products')}
              >
                Productos y Lotes
              </button>
              <button
                type="button"
                className={`nav-tab ${activeTab === 'suppliers' ? 'active' : ''}`}
                onClick={() => setActiveTab('suppliers')}
              >
                Proveedores y Márgenes
              </button>
            </>
          )}
          <button
            type="button"
            className={`nav-tab ${activeTab === 'dte' ? 'active' : ''}`}
            onClick={() => setActiveTab('dte')}
          >
            DTE SII
          </button>
          {session.role === 'ADMIN' && (
            <button
              type="button"
              className={`nav-tab ${activeTab === 'caf' ? 'active' : ''}`}
              onClick={() => setActiveTab('caf')}
            >
              Folios CAF
            </button>
          )}
        </nav>

        <div className="session-pill">
          <span className="badge badge-hero">{session.role}</span>
          <span>{session.email}</span>
          <button type="button" className="btn-ghost-dark" onClick={() => setSession(null)}>
            Salir
          </button>
        </div>
      </header>

      <main className="app-main">
        {activeTab === 'dashboard' && session.role === 'ADMIN' && (
          <ErpDashboard
            overview={session.demoMode ? demoOverview : overview}
            loading={overviewLoading}
            error={overviewError}
            onRefresh={() => loadOverview(session)}
            onNavigate={(tab) => setActiveTab(tab)}
          />
        )}

        {activeTab === 'pos' && (
          <div>
            <ShiftControlBar
              session={session}
              currentShift={currentShift}
              registers={registers}
              sales={sales}
              onShiftOpened={(shift) => setCurrentShift(shift)}
              onShiftClosed={() => setCurrentShift(null)}
            />

            <div className="pos-grid">
              <section className="panel">
                <div className="panel-title">
                  <span>Escaneo Rápido (Código de Barras / Pack / PLU)</span>
                  <span className="badge badge-hero">{products.length} ítems</span>
                </div>

                <form className="input-row" onSubmit={handleScanSubmit}>
                  <input
                    type="text"
                    placeholder="Escanea EAN (ej. 7801610001066) o escribe PLU (ej. 101)..."
                    value={scanCode}
                    onChange={(e) => setScanCode(e.target.value)}
                  />
                  <button type="submit" className="btn btn-primary">Agregar</button>
                </form>

                <div className="catalog-grid">
                  {products.map((p) => (
                    <button
                      key={`${p.productId}-${p.scannedCode}`}
                      type="button"
                      className="product-tile"
                      onClick={() => addToCart(p)}
                    >
                      <div className="product-name">{p.name}</div>
                      <div className="product-meta">
                        <span className="mono">{p.scannedCode}</span>
                        <span>Stock: {p.stockQuantity}</span>
                      </div>
                      <div className="product-price mono">
                        {formatClp(p.finalPrice)}{p.unitType === 'WEIGHT' ? ' /kg' : ''}
                      </div>
                    </button>
                  ))}
                </div>
              </section>

              <section className="panel">
                <div className="panel-title">
                  <span>Carrito y Emisión Tributaria SII</span>
                  {cart.length > 0 && (
                    <button type="button" className="btn btn-secondary btn-sm" onClick={() => setCart([])}>
                      Limpiar
                    </button>
                  )}
                </div>

                {feedback && <div className="alert alert-error">{feedback}</div>}

                {cart.length === 0 ? (
                  <div className="empty-state">
                    Escanea o selecciona productos del catálogo para iniciar una venta.
                  </div>
                ) : (
                  <table className="cart-table">
                    <thead>
                      <tr>
                        <th>Producto</th>
                        <th style={{ width: 88 }}>Cant.</th>
                        <th style={{ textAlign: 'right' }}>Subtotal</th>
                        <th style={{ width: 32 }} />
                      </tr>
                    </thead>
                    <tbody>
                      {cart.map((item, idx) => (
                        <tr key={item.product.scannedCode}>
                          <td>
                            <strong>{item.product.name}</strong>
                            <div style={{ fontSize: 11, color: 'var(--ink-500)' }}>
                              {item.product.packName} · {formatClp(item.product.finalPrice)}
                            </div>
                          </td>
                          <td>
                            <input
                              type="number"
                              step={item.product.unitType === 'WEIGHT' ? '0.1' : '1'}
                              min="0.1"
                              value={item.quantity}
                              onChange={(e) => {
                                const val = parseFloat(e.target.value);
                                if (Number.isNaN(val) || val <= 0) return;
                                setCart((prev) => prev.map((c, i) => (i === idx ? { ...c, quantity: val } : c)));
                              }}
                            />
                          </td>
                          <td className="mono" style={{ textAlign: 'right', fontWeight: 700 }}>
                            {formatClp(item.product.finalPrice * item.quantity)}
                          </td>
                          <td>
                            <button
                              type="button"
                              aria-label="Quitar producto"
                              className="btn btn-secondary btn-sm"
                              style={{ padding: '2px 7px' }}
                              onClick={() => setCart((prev) => prev.filter((_, i) => i !== idx))}
                            >
                              ×
                            </button>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                )}

                <div className="form-grid">
                  <div className="field">
                    <label htmlFor="dte-type">Documento SII</label>
                    <select id="dte-type" value={dteType} onChange={(e) => setDteType(Number(e.target.value) as 39 | 33)}>
                      <option value={39}>Boleta Electrónica (DTE 39)</option>
                      <option value={33}>Factura Electrónica (DTE 33)</option>
                    </select>
                  </div>
                  <div className="field">
                    <label htmlFor="pay-method">Medio de Pago</label>
                    <select id="pay-method" value={paymentMethod} onChange={(e) => setPaymentMethod(e.target.value as PaymentMethod)}>
                      <option value="CASH">Efectivo</option>
                      <option value="DEBIT">Débito Redcompra</option>
                      <option value="CREDIT">Crédito</option>
                      <option value="TRANSFER">Transferencia</option>
                    </select>
                  </div>
                </div>

                {dteType === 33 && (
                  <div className="form-grid">
                    <div className="field">
                      <label htmlFor="rut-rec">RUT Receptor</label>
                      <input id="rut-rec" type="text" value={rutReceptor} onChange={(e) => setRutReceptor(e.target.value)} />
                    </div>
                    <div className="field">
                      <label htmlFor="razon-rec">Razón Social</label>
                      <input id="razon-rec" type="text" value={razonSocialReceptor} onChange={(e) => setRazonSocialReceptor(e.target.value)} />
                    </div>
                    <div className="field" style={{ gridColumn: '1 / -1' }}>
                      <label htmlFor="giro-rec">Giro Receptor</label>
                      <input id="giro-rec" type="text" value={giroReceptor} onChange={(e) => setGiroReceptor(e.target.value)} />
                    </div>
                  </div>
                )}

                <div className="totals-box mono">
                  <div className="totals-row"><span>Neto</span><span>{formatClp(totalNet)}</span></div>
                  <div className="totals-row"><span>IVA (19%)</span><span>{formatClp(totalTax)}</span></div>
                  <div className="totals-row grand"><span>Total a Pagar</span><span>{formatClp(totalGross)}</span></div>
                </div>

                <button
                  type="button"
                  className="btn btn-primary"
                  style={{ width: '100%', padding: '12px' }}
                  disabled={cart.length === 0 || processing || !currentShift}
                  onClick={handleCheckout}
                >
                  {!currentShift
                    ? 'Abre un turno de caja para cobrar'
                    : processing
                      ? 'Emitiendo documento ante SII...'
                      : `Cobrar y Emitir ${dteType === 39 ? 'Boleta 39' : 'Factura 33'}`}
                </button>
              </section>
            </div>
          </div>
        )}

        {activeTab === 'sales' && (
          <SalesHistoryPanel
            session={session}
            sales={sales}
            loading={salesLoading}
            onRefresh={() => loadSales(session)}
            onPreviewDocument={(doc) => {
              setLastDocument(doc);
              setActiveTab('dte');
            }}
            onSaleCancelled={(cancelledSale) => {
              setSales((prev) => prev.map((s) => (s.id === cancelledSale.id ? cancelledSale : s)));
              if (session.demoMode) {
                // Restore demo stock & decrement CAF 61
                setProducts((prev) =>
                  prev.map((p) => {
                    const restored = cancelledSale.items
                      .filter((i) => i.productId === p.productId)
                      .reduce((sum, i) => sum + i.quantity * i.conversionFactor, 0);
                    return restored > 0
                      ? { ...p, stockQuantity: Number((p.stockQuantity + restored).toFixed(3)) }
                      : p;
                  })
                );
                setCafRanges((prev) =>
                  prev.map((c) =>
                    c.dteType === 61
                      ? { ...c, currentFolio: c.currentFolio + 1, remainingFolios: Math.max(0, c.remainingFolios - 1) }
                      : c
                  )
                );
              } else {
                loadBackendData(session);
              }
            }}
          />
        )}

        {activeTab === 'products' && session.role === 'ADMIN' && (
          <ProductsCrudPanel
            session={session}
            products={products}
            expiringBatches={expiringBatches}
            onProductsChanged={() => loadBackendData(session)}
            onDemoCreateProduct={(prod) => setProducts((prev) => [...prev, prod])}
            onDemoUpdateProduct={(productId, updates) =>
              setProducts((prev) => prev.map((p) => (p.productId === productId ? { ...p, ...updates } : p)))
            }
            onDemoDeleteProduct={(productId) =>
              setProducts((prev) => prev.filter((p) => p.productId !== productId))
            }
            onDemoCreateBatch={(batch) => {
              setExpiringBatches((prev) => [batch, ...prev]);
              setProducts((prev) =>
                prev.map((p) =>
                  p.productId === batch.productId
                    ? { ...p, stockQuantity: Number((p.stockQuantity + batch.initialQuantity).toFixed(3)) }
                    : p
                )
              );
            }}
          />
        )}

        {activeTab === 'suppliers' && session.role === 'ADMIN' && (
          <SuppliersMarginsPanel
            session={session}
            onDataChanged={() => loadBackendData(session)}
          />
        )}

        {activeTab === 'dte' && (
          <section className="panel">
            {lastDocument ? (
              <SiiDocumentPreview document={lastDocument} />
            ) : (
              <div className="empty-state">
                <p style={{ marginBottom: 14 }}>
                  Aún no has seleccionado o emitido un documento SII. Realiza una venta en <strong>Caja POS</strong> o reimprime desde <strong>Historial Ventas</strong>.
                </p>
                <div className="toolbar-group" style={{ justifyContent: 'center' }}>
                  <button type="button" className="btn btn-primary" onClick={() => setActiveTab('pos')}>
                    Ir a Caja POS
                  </button>
                  <button type="button" className="btn btn-secondary" onClick={() => setActiveTab('sales')}>
                    Ver Historial Ventas
                  </button>
                </div>
              </div>
            )}
          </section>
        )}

        {activeTab === 'caf' && session.role === 'ADMIN' && (
          <div className="dashboard-grid">
            <section className="panel">
              <div className="panel-title">
                <span>Folios CAF Autorizados (dte-sii-service)</span>
                <span className="badge badge-hero">{cafRanges.length} rangos</span>
              </div>
              <div className="table-wrap">
                <table className="data-table">
                  <thead>
                    <tr>
                      <th>Tipo DTE</th>
                      <th>Rango Autorizado</th>
                      <th>Último Usado</th>
                      <th>Disponibles</th>
                      <th>Ambiente</th>
                    </tr>
                  </thead>
                  <tbody>
                    {cafRanges.map((c) => (
                      <tr key={`${c.dteType}-${c.rangeStart}`}>
                        <td><strong>{c.dteType}</strong> — {c.dteTypeName}</td>
                        <td className="mono">{c.rangeStart} - {c.rangeEnd}</td>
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

            <section className="panel">
              <div className="panel-title">
                <span>Cargar Nuevo Rango CAF</span>
              </div>
              {cafFeedback && (
                <div className={`alert ${cafFeedback.type === 'success' ? 'alert-success' : 'alert-error'}`}>
                  {cafFeedback.text}
                </div>
              )}
              <form onSubmit={handleLoadCafRange}>
                <div className="form-grid">
                  <div className="field">
                    <label htmlFor="caf-type">Tipo DTE</label>
                    <select id="caf-type" value={newCafType} onChange={(e) => setNewCafType(Number(e.target.value))}>
                      <option value={39}>39 — Boleta Electrónica</option>
                      <option value={33}>33 — Factura Electrónica</option>
                      <option value={61}>61 — Nota de Crédito Electrónica</option>
                    </select>
                  </div>
                  <div className="field">
                    <label htmlFor="caf-env">Ambiente SII</label>
                    <select id="caf-env" value={newCafEnv} onChange={(e) => setNewCafEnv(e.target.value)}>
                      <option value="CERTIFICACION">CERTIFICACION (Maullin)</option>
                      <option value="PRODUCCION">PRODUCCION (Palena)</option>
                    </select>
                  </div>
                  <div className="field">
                    <label htmlFor="caf-start">Folio Inicial *</label>
                    <input id="caf-start" type="number" min="1" required value={newCafStart} onChange={(e) => setNewCafStart(e.target.value)} />
                  </div>
                  <div className="field">
                    <label htmlFor="caf-end">Folio Final *</label>
                    <input id="caf-end" type="number" min="1" required value={newCafEnd} onChange={(e) => setNewCafEnd(e.target.value)} />
                  </div>
                </div>
                <button type="submit" className="btn btn-primary" style={{ width: '100%' }}>
                  Registrar Rango CAF
                </button>
              </form>
            </section>
          </div>
        )}
      </main>
    </div>
  );
}
