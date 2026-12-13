import type {
  AuthSession,
  CafRange,
  CashRegister,
  CashShift,
  CreateBatchPayload,
  CreateProductPayload,
  DteDocumentRecord,
  DteType,
  ErpOverview,
  ExpiringBatch,
  MarginReport,
  PaymentMethod,
  Product,
  SaleRecord,
  SupplierSummary,
  UpdateProductPayload,
  XmlImportSummary,
} from '../types/erp';

const API_BASE = import.meta.env.VITE_API_URL || '';

async function request<T>(path: string, options: RequestInit = {}, token?: string): Promise<T> {
  const headers: Record<string, string> = {
    ...(options.headers as Record<string, string> | undefined),
  };
  if (token) {
    headers['Authorization'] = `Bearer ${token}`;
  }
  const res = await fetch(`${API_BASE}${path}`, { ...options, headers });
  if (!res.ok) {
    let message = `HTTP ${res.status}`;
    try {
      const err = await res.json();
      message = err.message || err.error || message;
    } catch {
      // ignore parse errors
    }
    throw new Error(message);
  }
  if (res.status === 204) {
    return undefined as T;
  }
  const contentType = res.headers.get('content-type') || '';
  if (contentType.includes('xml') || contentType.includes('text/plain')) {
    return (await res.text()) as unknown as T;
  }
  return (await res.json()) as T;
}

function extractHalList<T>(data: unknown): T[] {
  if (Array.isArray(data)) return data as T[];
  if (data && typeof data === 'object') {
    const obj = data as Record<string, unknown>;
    if (obj._embedded && typeof obj._embedded === 'object') {
      const first = Object.values(obj._embedded as Record<string, unknown>)[0];
      if (Array.isArray(first)) return first as T[];
    }
    if (Array.isArray(obj.content)) return obj.content as T[];
  }
  return [];
}

export const erpApi = {
  // Auth
  login: (email: string, password: string) =>
    request<AuthSession>('/api/auth/login', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ email, password }),
    }),

  // BFF Dashboard
  getErpOverview: (token: string) => request<ErpOverview>('/api/bff/erp-overview', {}, token),

  // Products & Stock
  getAvailableProducts: async (token: string): Promise<Product[]> => {
    const data = await request<unknown>('/api/products/available', {}, token);
    return extractHalList<Product>(data);
  },

  getAllProducts: async (token: string): Promise<Product[]> => {
    const data = await request<unknown>('/api/products', {}, token);
    return extractHalList<Product>(data);
  },

  scanProduct: (code: string, token: string) =>
    request<Product>(`/api/products/scan/${encodeURIComponent(code)}`, {}, token),

  createProduct: (payload: CreateProductPayload, token: string) =>
    request<Product>(
      '/api/products',
      {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload),
      },
      token
    ),

  updateProduct: (id: number, payload: UpdateProductPayload, token: string) =>
    request<Product>(
      `/api/products/${id}`,
      {
        method: 'PUT',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload),
      },
      token
    ),

  updateStock: (id: number, stockQuantity: number, token: string) =>
    request<Product>(
      `/api/products/${id}/stock`,
      {
        method: 'PATCH',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ stockQuantity }),
      },
      token
    ),

  deleteProduct: (id: number, token: string) =>
    request<void>(`/api/products/${id}`, { method: 'DELETE' }, token),

  // FEFO Batches
  getExpiringBatches: (days: number, token: string) =>
    request<ExpiringBatch[]>(`/api/inventory/batches/expiring?days=${days}`, {}, token),

  getProductBatches: (productId: number, token: string) =>
    request<ExpiringBatch[]>(`/api/inventory/batches/product/${productId}`, {}, token),

  createBatch: (payload: CreateBatchPayload, token: string) =>
    request<ExpiringBatch>(
      '/api/inventory/batches',
      {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload),
      },
      token
    ),

  // Suppliers & Margins
  importSupplierXml: (xmlContent: string, token: string) =>
    request<XmlImportSummary>(
      '/api/inventory/xml-import/raw',
      {
        method: 'POST',
        headers: { 'Content-Type': 'application/xml' },
        body: xmlContent,
      },
      token
    ),

  getSuppliersSummary: (token: string) =>
    request<SupplierSummary[]>('/api/inventory/suppliers/summary', {}, token),

  getMarginReport: (token: string) =>
    request<MarginReport>('/api/inventory/reports/margins', {}, token),

  // Cash Registers & Shifts
  getCashRegisters: (token: string) =>
    request<CashRegister[]>('/api/cash-registers', {}, token),

  getCurrentShift: (token: string) =>
    request<CashShift>('/api/shifts/current', {}, token),

  openShift: (cashRegisterId: number, openingAmount: number, token: string) =>
    request<CashShift>(
      '/api/shifts/open',
      {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ cashRegisterId, openingAmount }),
      },
      token
    ),

  closeShift: (shiftId: number, closingAmount: number, token: string) =>
    request<CashShift>(
      `/api/shifts/${shiftId}/close`,
      {
        method: 'PATCH',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ closingAmount }),
      },
      token
    ),

  // Sales & Cancellation (NC 61)
  getAllSales: async (token: string): Promise<SaleRecord[]> => {
    const data = await request<unknown>('/api/sales', {}, token);
    return extractHalList<SaleRecord>(data);
  },

  getMySales: async (token: string): Promise<SaleRecord[]> => {
    const data = await request<unknown>('/api/sales/my', {}, token);
    return extractHalList<SaleRecord>(data);
  },

  createSale: (
    payload: {
      cashShiftId: number;
      paymentMethod: PaymentMethod;
      dteType: DteType;
      rutReceptor?: string;
      razonSocialReceptor?: string;
      junaebVoucherCode?: string;
      junaebProvider?: string;
      junaebBeneficiaryRut?: string;
      junaebCardLast4?: string;
      items: Array<{
        productId: number;
        barcodeScanned: string;
        productName: string;
        unitType: string;
        quantity: number;
        conversionFactor: number;
        unitPrice: number;
        discountAmount: number;
      }>;
    },
    token: string
  ) =>
    request<SaleRecord>(
      '/api/sales',
      {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload),
      },
      token
    ),

  cancelSale: (saleId: number, reason: string, token: string) =>
    request<SaleRecord>(
      `/api/sales/${saleId}/cancel`,
      {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ reason }),
      },
      token
    ),

  // DTE SII & CAF
  getDtesBySale: async (saleId: number, token: string): Promise<DteDocumentRecord[]> => {
    const data = await request<unknown>(`/api/dte/by-sale/${saleId}/all`, {}, token);
    return extractHalList<DteDocumentRecord>(data);
  },

  getDteXmlById: (dteId: number, token: string) =>
    request<string>(`/api/dte/${dteId}/xml`, {}, token),

  getDteXmlBySale: async (saleId: number, token: string): Promise<string> => {
    const dte = await request<{ id: number }>(`/api/dte/by-sale/${saleId}`, {}, token);
    return request<string>(`/api/dte/${dte.id}/xml`, {}, token);
  },

  getCafFolios: (token: string) => request<CafRange[]>('/api/dte/caf', {}, token),

  loadCafRange: (
    payload: { dteType: number; rangeStart: number; rangeEnd: number; environment: string },
    token: string
  ) =>
    request<CafRange>(
      '/api/dte/caf',
      {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload),
      },
      token
    ),

  uploadCafXml: (xmlContent: string, environment: string, token: string) =>
    request<CafRange>(
      `/api/dte/caf/xml/raw?environment=${encodeURIComponent(environment)}`,
      {
        method: 'POST',
        headers: { 'Content-Type': 'application/xml' },
        body: xmlContent,
      },
      token
    ),

  getSiiConfigStatus: (token: string) =>
    request<import('../types/erp').SiiConfigStatus>('/api/dte/sii/config-status', {}, token),
};
