import { useEffect, useState } from 'react';
import { erpApi } from '../api/erpApi';
import type { AuthSession, CafRange, SiiConfigStatus } from '../types/erp';
import { formatDate } from '../utils/format';

interface Props {
  session: AuthSession;
  cafRanges: CafRange[];
  onCafUpdated: (newRange?: CafRange) => void;
}

export function CafSiiPanel({ session, cafRanges, onCafUpdated }: Props) {
  const [configStatus, setConfigStatus] = useState<SiiConfigStatus | null>(null);

  // Manual CAF range form
  const [newCafType, setNewCafType] = useState<number>(39);
  const [newCafStart, setNewCafStart] = useState('5001');
  const [newCafEnd, setNewCafEnd] = useState('10000');
  const [newCafEnv, setNewCafEnv] = useState('CERTIFICACION');

  // Official CAF .xml upload form
  const [cafXmlContent, setCafXmlContent] = useState('');
  const [cafXmlEnv, setCafXmlEnv] = useState('CERTIFICACION');
  const [busy, setBusy] = useState(false);
  const [feedback, setFeedback] = useState<{ type: 'success' | 'error'; text: string } | null>(null);

  useEffect(() => {
    if (session.demoMode) {
      setConfigStatus({
        provider: 'mock',
        httpProvider: 'generic',
        apiUrl: 'https://maullin.sii.cl',
        rutEmisor: '76123456-7',
        razonSocial: 'MINIMARKET ERP CHILE SPA',
        certificateConfigured: false,
        certificateValidNow: false,
      });
      return;
    }
    erpApi
      .getSiiConfigStatus(session.token)
      .then(setConfigStatus)
      .catch(() => setConfigStatus(null));
  }, [session]);

  const handleLoadManualCaf = async (e: React.FormEvent) => {
    e.preventDefault();
    setBusy(true);
    setFeedback(null);
    try {
      const start = Number(newCafStart);
      const end = Number(newCafEnd);
      if (session.demoMode) {
        const names: Record<number, string> = {
          39: 'Boleta Electrónica',
          33: 'Factura Electrónica',
          61: 'Nota de Crédito Electrónica',
        };
        onCafUpdated({
          id: Date.now(),
          dteType: newCafType,
          dteTypeName: names[newCafType] || `DTE ${newCafType}`,
          rangeStart: start,
          rangeEnd: end,
          currentFolio: start - 1,
          remainingFolios: end - start + 1,
          environment: newCafEnv,
          active: true,
          hasCafXml: false,
        });
      } else {
        await erpApi.loadCafRange(
          { dteType: newCafType, rangeStart: start, rangeEnd: end, environment: newCafEnv },
          session.token
        );
        onCafUpdated();
      }
      setFeedback({ type: 'success', text: `Rango CAF manual DTE ${newCafType} (${start} - ${end}) cargado.` });
    } catch (err) {
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : 'Error cargando rango CAF' });
    } finally {
      setBusy(false);
    }
  };

  const handleCafFileChange = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    setCafXmlContent(await file.text());
  };

  const handleUploadCafXml = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!cafXmlContent.trim()) {
      setFeedback({ type: 'error', text: 'Selecciona un archivo CAF .xml oficial del SII o pega su contenido.' });
      return;
    }
    setBusy(true);
    setFeedback(null);
    try {
      if (session.demoMode) {
        const tdMatch = cafXmlContent.match(/<TD>(\d+)<\/TD>/i);
        const dMatch = cafXmlContent.match(/<D>(\d+)<\/D>/i);
        const hMatch = cafXmlContent.match(/<H>(\d+)<\/H>/i);
        const reMatch = cafXmlContent.match(/<RE>([^<]+)<\/RE>/i);
        const dteType = tdMatch ? Number(tdMatch[1]) : 39;
        const start = dMatch ? Number(dMatch[1]) : 5001;
        const end = hMatch ? Number(hMatch[1]) : 5500;
        const names: Record<number, string> = {
          39: 'Boleta Electrónica',
          33: 'Factura Electrónica',
          61: 'Nota de Crédito Electrónica',
        };
        onCafUpdated({
          id: Date.now(),
          dteType,
          dteTypeName: names[dteType] || `DTE ${dteType}`,
          rangeStart: start,
          rangeEnd: end,
          currentFolio: start - 1,
          remainingFolios: end - start + 1,
          environment: cafXmlEnv,
          active: true,
          rutEmisor: reMatch ? reMatch[1].trim() : '76123456-7',
          authorizationDate: new Date().toISOString().slice(0, 10),
          hasCafXml: true,
        });
        setFeedback({ type: 'success', text: `CAF .xml DTE ${dteType} (${start} - ${end}) cargado en Modo Demo.` });
      } else {
        const created = await erpApi.uploadCafXml(cafXmlContent, cafXmlEnv, session.token);
        onCafUpdated();
        setFeedback({
          type: 'success',
          text: `CAF .xml oficial del SII cargado (DTE ${created.dteType}, folios ${created.rangeStart}-${created.rangeEnd}) con firma RSA activa para TED.`,
        });
      }
      setCafXmlContent('');
    } catch (err) {
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : 'Error cargando CAF .xml' });
    } finally {
      setBusy(false);
    }
  };

  return (
    <div>
      <div className="page-header">
        <div>
          <h2>Folios CAF y Configuración SII (Maullin / Producción)</h2>
          <p className="page-subtitle">
            Carga de archivos CAF <code>.xml</code> oficiales del SII, estado de firma digital XMLDSig (<code>.pfx</code>/<code>.p12</code>) y adaptador de envío externo.
          </p>
        </div>
      </div>

      {configStatus && (
        <section className="kpi-grid" aria-label="Estado de preparación SII">
          <article className="kpi-card hero-featured">
            <div className="kpi-label">Adaptador SII Activo</div>
            <div className="kpi-value mono">{configStatus.provider.toUpperCase()}</div>
            <div className="kpi-meta">
              {configStatus.provider === 'http'
                ? `Proveedor HTTP: ${configStatus.httpProvider.toUpperCase()}`
                : 'Simulación local (cambia con SII_PROVIDER=http)'}
            </div>
          </article>

          <article className="kpi-card">
            <div className="kpi-label">Certificado Digital (.pfx / .p12)</div>
            <div className="kpi-value" style={{ fontSize: 18 }}>
              <span className={`badge ${configStatus.certificateValidNow ? 'badge-green' : configStatus.certificateConfigured ? 'badge-red' : 'badge-amber'}`}>
                {configStatus.certificateValidNow
                  ? 'XMLDSig ACTIVO Y VIGENTE'
                  : configStatus.certificateConfigured
                    ? 'CONFIGURADO (REVISAR)'
                    : 'PENDIENTE DE CONFIGURAR'}
              </span>
            </div>
            <div className="kpi-meta">
              {configStatus.certificateSubject
                ? configStatus.certificateSubject
                : 'Configura SII_CERT_PATH y SII_CERT_PASSWORD'}
            </div>
          </article>

          <article className="kpi-card">
            <div className="kpi-label">Endpoint SII / Proveedor DTE</div>
            <div className="kpi-value mono" style={{ fontSize: 14, wordBreak: 'break-all' }}>
              {configStatus.apiUrl}
            </div>
            <div className="kpi-meta">
              Perfiles soportados: simpleapi · libredte · haulmer · generic
            </div>
          </article>

          <article className="kpi-card">
            <div className="kpi-label">Contribuyente Emisor</div>
            <div className="kpi-value mono" style={{ fontSize: 20 }}>{configStatus.rutEmisor}</div>
            <div className="kpi-meta">{configStatus.razonSocial}</div>
          </article>
        </section>
      )}

      {feedback && (
        <div className={`alert ${feedback.type === 'success' ? 'alert-success' : 'alert-error'}`}>
          {feedback.text}
        </div>
      )}

      <section className="panel" style={{ marginBottom: 20 }}>
        <div className="panel-title">
          <span>Rangos de Folios CAF Autorizados</span>
          <span className="badge badge-hero">{cafRanges.length} rango(s)</span>
        </div>
        <div className="table-wrap">
          <table className="data-table">
            <thead>
              <tr>
                <th>Tipo DTE</th>
                <th>Rango Autorizado</th>
                <th>Último Usado</th>
                <th>Disponibles</th>
                <th>Origen / Firma TED</th>
                <th>Ambiente</th>
              </tr>
            </thead>
            <tbody>
              {cafRanges.map((c) => (
                <tr key={`${c.id ?? c.dteType}-${c.rangeStart}`}>
                  <td>
                    <strong>{c.dteType}</strong> — {c.dteTypeName}
                    {c.authorizationDate && (
                      <div style={{ fontSize: 11, color: 'var(--ink-500)' }}>
                        Autorizado: {formatDate(c.authorizationDate)}
                      </div>
                    )}
                  </td>
                  <td className="mono">{c.rangeStart} - {c.rangeEnd}</td>
                  <td className="mono">{c.currentFolio}</td>
                  <td className="mono" style={{ fontWeight: 700, color: c.remainingFolios < 50 ? 'var(--danger)' : 'var(--hero)' }}>
                    {c.remainingFolios}
                  </td>
                  <td>
                    <span className={`badge ${c.hasCafXml ? 'badge-hero' : 'badge-slate'}`}>
                      {c.hasCafXml ? 'CAF .xml Oficial (RSA)' : 'Rango Manual'}
                    </span>
                  </td>
                  <td><span className="badge badge-slate">{c.environment}</span></td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </section>

      <div className="dashboard-grid">
        <section className="panel">
          <div className="panel-title">
            <span>Subir Archivo CAF .xml Oficial del SII</span>
            <span className="badge badge-green">Firma RSA-SHA1 TED</span>
          </div>
          <p style={{ marginTop: 0, fontSize: 13, color: 'var(--ink-500)' }}>
            Carga el archivo <code>.xml</code> descargado desde <strong>sii.cl</strong> (<code>&lt;AUTORIZACION&gt;&lt;CAF&gt;...&lt;RSASK&gt;</code>). Se valida la clave privada RSA y se activa el timbraje electrónico real del nodo <code>&lt;TED&gt;</code>.
          </p>
          <form onSubmit={handleUploadCafXml}>
            <div className="form-grid">
              <div className="field">
                <label htmlFor="caf-xml-file">Archivo CAF (.xml)</label>
                <input id="caf-xml-file" type="file" accept=".xml,text/xml,application/xml" onChange={handleCafFileChange} />
              </div>
              <div className="field">
                <label htmlFor="caf-xml-env">Ambiente SII</label>
                <select id="caf-xml-env" value={cafXmlEnv} onChange={(e) => setCafXmlEnv(e.target.value)}>
                  <option value="CERTIFICACION">CERTIFICACION (Maullin)</option>
                  <option value="PRODUCCION">PRODUCCION (Palena)</option>
                </select>
              </div>
            </div>
            <div className="field" style={{ marginBottom: 12 }}>
              <label htmlFor="caf-xml-text">Contenido XML CAF</label>
              <textarea
                id="caf-xml-text"
                rows={6}
                className="mono"
                placeholder="<AUTORIZACION><CAF version='1.0'>...</CAF><RSASK>-----BEGIN RSA PRIVATE KEY-----...</RSASK></AUTORIZACION>"
                value={cafXmlContent}
                onChange={(e) => setCafXmlContent(e.target.value)}
              />
            </div>
            <button type="submit" className="btn btn-primary" style={{ width: '100%' }} disabled={busy}>
              {busy ? 'Validando y guardando CAF...' : 'Cargar CAF .xml Oficial al ERP'}
            </button>
          </form>
        </section>

        <section className="panel">
          <div className="panel-title">
            <span>Cargar Rango CAF Manual (Desarrollo / QA)</span>
          </div>
          <p style={{ marginTop: 0, fontSize: 13, color: 'var(--ink-500)' }}>
            Registra rápidamente un rango numérico de folios para pruebas locales sin archivo CAF XML del SII.
          </p>
          <form onSubmit={handleLoadManualCaf}>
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
            <button type="submit" className="btn btn-secondary" style={{ width: '100%' }} disabled={busy}>
              Registrar Rango Manual
            </button>
          </form>
        </section>
      </div>
    </div>
  );
}
