import type { EmittedDocument, PaymentMethod } from '../types/erp';

export const formatClp = (amount: number | null | undefined): string =>
  new Intl.NumberFormat('es-CL', {
    style: 'currency',
    currency: 'CLP',
    maximumFractionDigits: 0,
  }).format(Math.round(amount ?? 0));

export const formatDateTime = (iso?: string | null): string => {
  if (!iso) return '—';
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return iso;
  return d.toLocaleString('es-CL', { dateStyle: 'short', timeStyle: 'short' });
};

export const formatDate = (iso?: string | null): string => {
  if (!iso) return '—';
  const normalized = iso.length === 10 ? `${iso}T00:00:00` : iso;
  const d = new Date(normalized);
  if (Number.isNaN(d.getTime())) return iso;
  return d.toLocaleDateString('es-CL', { dateStyle: 'medium' });
};

export const paymentMethodLabel = (method: PaymentMethod | string): string => {
  switch (method) {
    case 'CASH':
      return 'Efectivo';
    case 'DEBIT':
      return 'Débito Redcompra';
    case 'CREDIT':
      return 'Crédito';
    case 'TRANSFER':
      return 'Transferencia';
    case 'MIXED':
      return 'Mixto';
    case 'JUNAEB':
      return 'Tarjeta JUNAEB (BAES)';
    default:
      return method;
  }
};

export const dteTypeLabel = (dteType: number | null | undefined): string => {
  switch (dteType) {
    case 0:
      return 'Comprobante JUNAEB (BAES)';
    case 39:
      return 'Boleta Electrónica (39)';
    case 33:
      return 'Factura Electrónica (33)';
    case 61:
      return 'Nota de Crédito (61)';
    default:
      return `DTE ${dteType ?? '-'}`;
  }
};

export function buildJunaebVoucherText(doc: Omit<EmittedDocument, 'xmlContent'>): string {
  const lines = doc.items
    .map(
      (i) =>
        `  - ${i.name} | Cant: ${i.quantity} | Unit: ${formatClp(i.unitPrice)} | Total: ${formatClp(i.lineTotal)}`
    )
    .join('\n');
  return [
    '================================================',
    '     COMPROBANTE DE COMPRA JUNAEB (BAES)',
    '================================================',
    `Comercio:         ${doc.razonSocialEmisor}`,
    `RUT Comercio:     ${doc.rutEmisor}`,
    `Dirección:        ${doc.dirEmisor}, ${doc.cmnaEmisor}`,
    `Fecha / Hora:     ${formatDateTime(doc.emittedAt)}`,
    `N° Venta:         ${doc.saleNumber}`,
    `Operador BAES:    ${doc.junaebProvider || 'EDENRED'}`,
    `Cód. Autoriz.:    ${doc.junaebVoucherCode || doc.siiTrackId}`,
    doc.junaebBeneficiaryRut ? `RUT Beneficiario: ${doc.junaebBeneficiaryRut}` : null,
    doc.junaebCardLast4 ? `Tarjeta BAES:     **** ${doc.junaebCardLast4}` : null,
    '------------------------------------------------',
    'DETALLE ALIMENTOS AUTORIZADOS:',
    lines,
    '------------------------------------------------',
    `Neto:             ${formatClp(doc.subtotalNet)}`,
    `IVA (19%):        ${formatClp(doc.taxTotal)}`,
    `TOTAL PAGADO:     ${formatClp(doc.totalAmount)}`,
    '================================================',
    'Uso exclusivo alimentación Beca BAES JUNAEB.',
    'Prohibida la venta de alcohol, tabaco o dinero.',
  ]
    .filter(Boolean)
    .join('\n');
}

export function buildMockXml(doc: Omit<EmittedDocument, 'xmlContent'>): string {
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

  const refBlock =
    doc.refDteType && doc.refFolio
      ? `
    <Referencia>
      <NroLinRef>1</NroLinRef>
      <TpoDocRef>${doc.refDteType}</TpoDocRef>
      <FolioRef>${doc.refFolio}</FolioRef>
      <FchRef>${doc.refDate || doc.emittedAt.slice(0, 10)}</FchRef>
      <CodRef>${doc.refCodRef ?? 1}</CodRef>
      <RazonRef>${doc.refReason || 'Anulación de venta POS'}</RazonRef>
    </Referencia>`
      : '';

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
${details}${refBlock}
    <TED version="1.0"><DD><RE>${doc.rutEmisor}</RE><TD>${doc.dteType}</TD><F>${doc.folio}</F><MNT>${Math.round(doc.totalAmount)}</MNT></DD><FRMT algoritmo="SHA1withRSA">DEMO-TIMBRE-SII-CHILE==</FRMT></TED>
  </Documento>
</DTE>`;
}
