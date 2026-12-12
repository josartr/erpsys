import { useState } from 'react';
import { erpApi } from '../api/erpApi';
import type { AuthSession, XmlImportSummary } from '../types/erp';

const SAMPLE_XML = `<?xml version="1.0" encoding="UTF-8"?>
<DTE xmlns="http://www.sii.cl/SiiDte" version="1.0">
  <Documento ID="F90500">
    <Encabezado>
      <IdDoc><TipoDTE>33</TipoDTE><Folio>90500</Folio><FchEmis>2026-12-12</FchEmis></IdDoc>
      <Emisor><RUTEmisor>76543210-K</RUTEmisor><RznSoc>Distribuidora Alimentos Chile SpA</RznSoc></Emisor>
      <Totales><MntNeto>36000</MntNeto><IVA>6840</IVA><MntTotal>42840</MntTotal></Totales>
    </Encabezado>
    <Detalle>
      <NroLinDet>1</NroLinDet>
      <CdgItem><TpoCodigo>EAN13</TpoCodigo><VlrCodigo>7801610001011</VlrCodigo></CdgItem>
      <NmbItem>Bebida Cola Lata 350ml</NmbItem>
      <QtyItem>24</QtyItem>
      <PrcItem>620</PrcItem>
      <MontoItem>14880</MontoItem>
    </Detalle>
    <Detalle>
      <NroLinDet>2</NroLinDet>
      <CdgItem><TpoCodigo>EAN13</TpoCodigo><VlrCodigo>7808888111222</VlrCodigo></CdgItem>
      <NmbItem>Aceite Maravilla 1L</NmbItem>
      <QtyItem>12</QtyItem>
      <PrcItem>1760</PrcItem>
      <MontoItem>21120</MontoItem>
    </Detalle>
  </Documento>
</DTE>`;

interface Props {
  session: AuthSession;
  onImported: () => void;
}

export function XmlImportPanel({ session, onImported }: Props) {
  const [xmlContent, setXmlContent] = useState(SAMPLE_XML);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [result, setResult] = useState<XmlImportSummary | null>(null);

  const handleFileChange = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    const text = await file.text();
    setXmlContent(text);
  };

  const handleImport = async () => {
    setLoading(true);
    setError(null);
    setResult(null);
    try {
      if (session.demoMode) {
        setResult({
          invoiceId: Math.floor(Math.random() * 100) + 1,
          supplierRut: '76543210-K',
          supplierName: 'Distribuidora Alimentos Chile SpA',
          folio: 90500,
          totalAmount: 42840,
          productsUpdated: 1,
          productsCreated: 1,
        });
      } else {
        const res = await erpApi.importSupplierXml(xmlContent, session.token);
        setResult(res);
        onImported();
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Error importando factura XML');
    } finally {
      setLoading(false);
    }
  };

  return (
    <section className="panel">
      <div className="panel-title">
        <span>Importación de Facturas XML de Proveedores (DTE 33 SII)</span>
        <span className="badge badge-green">Protegido contra XXE</span>
      </div>
      <p style={{ marginTop: 0, color: 'var(--text-muted)', fontSize: 13 }}>
        Carga un archivo XML recibido de tu proveedor para incrementar stock automáticamente, actualizar costos y registrar lotes en <code>inventory-service</code>.
      </p>

      <div style={{ marginBottom: 12 }}>
        <input type="file" accept=".xml,text/xml,application/xml" onChange={handleFileChange} />
      </div>

      <textarea
        rows={11}
        className="mono"
        value={xmlContent}
        onChange={(e) => setXmlContent(e.target.value)}
        aria-label="Contenido XML de factura de proveedor"
      />

      {error && <div className="alert alert-error" style={{ marginTop: 12 }}>{error}</div>}
      {result && (
        <div className="alert alert-success" style={{ marginTop: 12 }}>
          <strong>Factura folio {result.folio} importada ({result.supplierName} — {result.supplierRut}):</strong>{' '}
          {result.productsUpdated} producto(s) con stock actualizado, {result.productsCreated} producto(s) creado(s).
        </div>
      )}

      <div style={{ marginTop: 12, display: 'flex', justifyContent: 'flex-end' }}>
        <button type="button" className="btn btn-primary" disabled={loading} onClick={handleImport}>
          {loading ? 'Procesando XML...' : 'Importar Factura XML al Inventario'}
        </button>
      </div>
    </section>
  );
}
