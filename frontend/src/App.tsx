import { useCallback, useEffect, useState } from 'react';
import { erpApi } from './api/erpApi';
import { SiiDocumentPreview } from './components/SiiDocumentPreview';
import { XmlImportPanel } from './components/XmlImportPanel';
import type {
  AuthSession,
  CafRange,
  CartItem,
  DteType,
  EmittedDocument,
  PaymentMethod,
  Product,
} from './types/erp';

const DEMO_PRODUCTS: Product[] = [
  {
    productId: 1,
    sku: 'BEB-COLA-350',
    name: 'Bebida Cola Lata 350ml',
    unitType: 'UNIT',
    scannedCode: '7801610001011',
    packName: 'Unidad 350ml',
    conversionFactor: 1,
    unitSalePrice: 1000,
    finalPrice: 1000,
    stockQuantity: 120,
  },
  {
    productId: 1,
    sku: 'BEB-COLA-350-P6',
    name: 'Bebida Cola Lata 350ml (Pack 6)',
    unitType: 'UNIT',
    scannedCode: '7801610001066',
    packName: 'Pack 6 Latas',
    conversionFactor: 6,
    unitSalePrice: 1000,
    finalPrice: 5400,
    stockQuantity: 120,
  },
  {
    productId: 2,
    sku: 'PAN-MARRAQ-KG',
    pluCode: '101',
    name: 'Pan Marraqueta',
    unitType: 'WEIGHT',
    scannedCode: '101',
    packName: 'Granel (Kg)',
    conversionFactor: 1,
    unitSalePrice: 2190,
    finalPrice: 2190,
    stockQuantity: 45.5,
  },
  {
    productId: 3,
    sku: 'ACE-MAR-1L',
    name: 'Aceite Maravilla 1L',
    unitType: 'UNIT',
    scannedCode: '7808888111222',
    packName: 'Botella 1L',
    conversionFactor: 1,
    unitSalePrice: 2390,
    finalPrice: 2390,
    stockQuantity: 18,
  },
];

const DEMO_CAF: CafRange[] = [
  { dteType: 39, dteTypeName: 'Boleta Electrónica', rangeStart: 1, rangeEnd: 5000, currentFolio: 1, remainingFolios: 4999, environment: 'CERTIFICACION' },
  { dteType: 33, dteTypeName: 'Factura Electrónica', rangeStart: 1, rangeEnd: 1000, currentFolio: 1, remainingFolios: 999, environment: 'CERTIFICACION' },
  { dteType: 61, dteTypeName: 'Nota de Crédito Electrónica', rangeStart: 1, rangeEnd: 500, currentFolio: 0, remainingFolios: 500, environment: 'CERTIFICACION' },
];

const formatClp = (n: number) =>
  new Intl.NumberFormat('es-CL', { style: 'currency', currency: 'CLP', maximumFractionDigits: 0 }).format(Math.round(n));

function buildMockXml(doc: Omit<EmittedDocument, 'xmlContent'>): string {
  const details = doc.items
    .map(
      (i, idx) => `    <Detalle>
      <NroLinDet>${idx + 1}</NroLinDet>
      <NmbItem>${i.name}</NmbItem>
      <QtyItem>${i.quantity}</QtyItem>
      <PrcItem>${Math.round(i.unitPrice)}</PrcItem>
      <MontoItem>${Math.round(i.lineTotal)}</MontoItem>
    </Detalle>`
    )
    .join('\n');

  return `<?xml version="1.0" encoding="ISO-8859-1"?>
<DTE xmlns="http://www.sii.cl/SiiDte" version="1.0">
  <Documento ID="T${doc.dteType}F${doc.folio}">
    <Encabezado>
      <IdDoc>
        <TipoDTE>${doc.dteType}</TipoDTE>
        <Folio>${doc.folio}</Folio>
        <FchEmis>${doc.emittedAt.slice(0, 10)}</FchEmis>
      </IdDoc>
      <Emisor>
        <RUTEmisor>${doc.rutEmisor}</RUTEmisor>
        <RznSoc>${doc.razonSocialEmisor}</RznSoc>
        <GiroEmis>${doc.giroEmisor}</GiroEmis>
        <DirOrigen>${doc.dirEmisor}</DirOrigen>
        <CmnaOrigen>${doc.cmnaEmisor}</CmnaOrigen>
      </Emisor>
      <Receptor>
        <RUTRecep>${doc.rutReceptor}</RUTRecep>
        <RznSocRecep>${doc.razonSocialReceptor}</RznSocRecep>
      </Receptor>
      <Totales>
        <MntNeto>${Math.round(doc.subtotalNet)}</MntNeto>
        <TasaIVA>19</TasaIVA>
        <IVA>${Math.round(doc.taxTotal)}</IVA>
        <MntTotal>${Math.round(doc.totalAmount)}</MntTotal>
      </Totales>
    </Encabezado>
${details}
    <TED version="1.0"><DD><RE>${doc.rutEmisor}</RE><TD>${doc.dteType}</TD><F>${doc.folio}</F><MNT>${Math.round(doc.totalAmount)}</MNT></DD><FRMT algoritmo="SHA1withRSA">DEMO-TIMBRE-SII-CHILE==</FRMT></TED>
  </Documento>
</DTE>`;
}

export default function App() {
  const [session, setSession] = useState<AuthSession | null>(null);
  const [email, setEmail] = useState('admin@minimarket.cl');
  const [password, setPassword] = useState('admin123');
  const [loginError, setLoginError] = useState<string | null>(null);

  const [activeTab, setActiveTab] = useState<'pos' | 'dte' | 'xml' | 'caf'>('pos');
  const [products, setProducts] = useState<Product[]>(DEMO_PRODUCTS);
  const [cafRanges, setCafRanges] = useState<CafRange[]>(DEMO_CAF);
  const [scanCode, setScanCode] = useState('');
  const [cart, setCart] = useState<CartItem[]>([
    { product: DEMO_PRODUCTS[1], quantity: 1 },
    { product: DEMO_PRODUCTS[2], quantity: 1.5 },
  ]);
  const [paymentMethod, setPaymentMethod] = useState<PaymentMethod>('CASH');
  const [dteType, setDteType] = useState<DteType>(39);
  const [rutReceptor, setRutReceptor] = useState('77112233-4');
  const [razonSocialReceptor, setRazonSocialReceptor] = useState('COMERCIAL CLIENTE SPA');
  const [giroReceptor, setGiroReceptor] = useState('COMERCIO AL POR MAYOR');
  const [feedback, setFeedback] = useState<string | null>(null);
  const [processing, setProcessing] = useState(false);
  const [demoFolioCounter, setDemoFolioCounter] = useState({ 39: 1, 33: 1 });
  const [lastDocument, setLastDocument] = useState<EmittedDocument | null>(null);

  const loadBackendData = useCallback(async (sess: AuthSession) => {
    if (sess.demoMode) {
      setProducts(DEMO_PRODUCTS);
      setCafRanges(DEMO_CAF);
      return;
    }
    try {
      const prods = await erpApi.getAvailableProducts(sess.token);
      if (prods.length > 0) setProducts(prods);
      if (sess.role === 'ADMIN') {
        const caf = await erpApi.getCafFolios(sess.token);
        setCafRanges(caf);
      }
    } catch {
      // keep current state if backend unavailable
    }
  }, []);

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
    } catch (err) {
      setLoginError(
        (err instanceof Error ? err.message : 'Error de autenticación') +
          ' — ¿El backend está corriendo en :8080? Puedes usar "Entrar en Modo Demo" para probar la boleta/factura ahora mismo.'
      );
    }
  };

  const enterDemoMode = () => {
    setSession({
      token: 'demo-jwt',
      userId: 1,
      email: 'admin@minimarket.cl',
      username: 'admin',
      fullName: 'Administrador Minimarket (Demo)',
      role: 'ADMIN',
      demoMode: true,
    });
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
        const baseDoc = {
          saleId: Date.now(),
          saleNumber: `VTA-${new Date().toISOString().slice(0, 10).replace(/-/g, '')}-${String(nextFolio).padStart(4, '0')}`,
          dteType,
          folio: nextFolio,
          siiTrackId: `SII-MOCK-${dteType}-${nextFolio}-DEMO`,
          siiStatus: 'ACCEPTED',
          paymentMethod,
          emittedAt: new Date().toISOString(),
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
        setLastDocument({ ...baseDoc, xmlContent: buildMockXml(baseDoc) });
        setCart([]);
        setActiveTab('dte');
      } else {
        const shiftId = await erpApi.openOrGetShift(session.token);
        const created = await erpApi.createSale(
          {
            cashShiftId: shiftId,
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
        loadBackendData(session);
        setActiveTab('dte');
      }
    } catch (err) {
      setFeedback(err instanceof Error ? err.message : 'Error al emitir venta/DTE');
    } finally {
      setProcessing(false);
    }
  };

  if (!session) {
    return (
      <main className="login-shell">
        <div className="login-card">
          <div className="brand" style={{ marginBottom: 18 }}>
            <div className="brand-mark">M</div>
            <div>
              <h1>Minimarket ERP &amp; POS</h1>
              <div className="brand-sub">Facturación Electrónica SII Chile</div>
            </div>
          </div>

          {loginError && <div className="alert alert-error">{loginError}</div>}

          <form onSubmit={handleLogin}>
            <div className="field" style={{ marginBottom: 12 }}>
              <label htmlFor="login-email">Correo electrónico</label>
              <input id="login-email" type="email" value={email} onChange={(e) => setEmail(e.target.value)} required />
            </div>
            <div className="field" style={{ marginBottom: 16 }}>
              <label htmlFor="login-pass">Contraseña</label>
              <input id="login-pass" type="password" value={password} onChange={(e) => setPassword(e.target.value)} required />
            </div>
            <button type="submit" className="btn btn-primary" style={{ width: '100%', marginBottom: 10 }}>
              Ingresar al Backend (:8080)
            </button>
          </form>

          <button type="button" className="btn btn-secondary" style={{ width: '100%' }} onClick={enterDemoMode}>
            Entrar en Modo Demo (sin backend local)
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
            <div className="brand-sub">{session.demoMode ? 'Modo Demo Interactivo' : 'Conectado a Gateway :8080'}</div>
          </div>
        </div>

        <nav className="nav-tabs" aria-label="Módulos del ERP">
          <button type="button" className={`nav-tab ${activeTab === 'pos' ? 'active' : ''}`} onClick={() => setActiveTab('pos')}>
            Caja POS
          </button>
          <button type="button" className={`nav-tab ${activeTab === 'dte' ? 'active' : ''}`} onClick={() => setActiveTab('dte')}>
            Boleta / Factura SII
          </button>
          {session.role === 'ADMIN' && (
            <>
              <button type="button" className={`nav-tab ${activeTab === 'xml' ? 'active' : ''}`} onClick={() => setActiveTab('xml')}>
                Importar XML Proveedor
              </button>
              <button type="button" className={`nav-tab ${activeTab === 'caf' ? 'active' : ''}`} onClick={() => setActiveTab('caf')}>
                Folios CAF
              </button>
            </>
          )}
        </nav>

        <div className="session-pill">
          <span className="badge badge-green">{session.role}</span>
          <span>{session.email}</span>
          <button type="button" className="btn btn-secondary" style={{ padding: '5px 10px' }} onClick={() => setSession(null)}>
            Salir
          </button>
        </div>
      </header>

      <main className="app-main">
        {activeTab === 'pos' && (
          <div className="pos-grid">
            <section className="panel">
              <div className="panel-title">
                <span>Escaneo Rápido (Código de Barras / Pack / PLU)</span>
                <span className="badge badge-amber">{products.length} ítems</span>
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
                  <button key={`${p.productId}-${p.scannedCode}`} type="button" className="product-tile" onClick={() => addToCart(p)}>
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
                  <button type="button" className="btn btn-secondary" style={{ padding: '4px 10px', fontSize: 12 }} onClick={() => setCart([])}>
                    Limpiar
                  </button>
                )}
              </div>

              {feedback && <div className="alert alert-error">{feedback}</div>}

              {cart.length === 0 ? (
                <p style={{ color: 'var(--text-muted)', textAlign: 'center', padding: '24px 0' }}>
                  Escanea o selecciona productos del catálogo para iniciar una venta.
                </p>
              ) : (
                <table className="cart-table">
                  <thead>
                    <tr>
                      <th>Producto</th>
                      <th style={{ width: 85 }}>Cant.</th>
                      <th style={{ textAlign: 'right' }}>Subtotal</th>
                    </tr>
                  </thead>
                  <tbody>
                    {cart.map((item, idx) => (
                      <tr key={item.product.scannedCode}>
                        <td>
                          <strong>{item.product.name}</strong>
                          <div style={{ fontSize: 11, color: 'var(--text-muted)' }}>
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
                              if (isNaN(val) || val <= 0) return;
                              setCart((prev) => prev.map((c, i) => (i === idx ? { ...c, quantity: val } : c)));
                            }}
                          />
                        </td>
                        <td className="mono" style={{ textAlign: 'right', fontWeight: 600 }}>
                          {formatClp(item.product.finalPrice * item.quantity)}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              )}

              <div className="form-grid">
                <div className="field">
                  <label htmlFor="dte-type">Documento SII</label>
                  <select id="dte-type" value={dteType} onChange={(e) => setDteType(Number(e.target.value) as DteType)}>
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
                disabled={cart.length === 0 || processing}
                onClick={handleCheckout}
              >
                {processing ? 'Emitiendo documento ante SII...' : `Cobrar y Emitir ${dteType === 39 ? 'Boleta 39' : 'Factura 33'}`}
              </button>
            </section>
          </div>
        )}

        {activeTab === 'dte' && (
          <section className="panel">
            {lastDocument ? (
              <SiiDocumentPreview document={lastDocument} />
            ) : (
              <div style={{ textAlign: 'center', padding: '32px 16px' }}>
                <p style={{ color: 'var(--text-muted)', marginBottom: 14 }}>
                  Aún no has emitido un documento en esta sesión. Realiza una venta en <strong>Caja POS</strong> para ver tu Boleta Electrónica (39) o Factura Electrónica (33) con timbre SII.
                </p>
                <button type="button" className="btn btn-primary" onClick={() => setActiveTab('pos')}>
                  Ir a Caja POS
                </button>
              </div>
            )}
          </section>
        )}

        {activeTab === 'xml' && <XmlImportPanel session={session} onImported={() => loadBackendData(session)} />}

        {activeTab === 'caf' && (
          <section className="panel">
            <div className="panel-title">
              <span>Estado de Folios CAF Autorizados (dte-sii-service)</span>
            </div>
            <table className="cart-table">
              <thead>
                <tr>
                  <th>Tipo DTE</th>
                  <th>Rango Autorizado</th>
                  <th>Último Folio Usado</th>
                  <th>Folios Disponibles</th>
                  <th>Ambiente</th>
                </tr>
              </thead>
              <tbody>
                {cafRanges.map((c) => (
                  <tr key={`${c.dteType}-${c.rangeStart}`}>
                    <td><strong>{c.dteType}</strong> — {c.dteTypeName}</td>
                    <td className="mono">{c.rangeStart} - {c.rangeEnd}</td>
                    <td className="mono">{c.currentFolio}</td>
                    <td className="mono" style={{ fontWeight: 700, color: 'var(--primary)' }}>{c.remainingFolios}</td>
                    <td><span className="badge badge-amber">{c.environment}</span></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </section>
        )}
      </main>
    </div>
  );
}
