import type { AuthSession, CafRange, DteType, PaymentMethod, Product, XmlImportSummary } from '../types/erp';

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
  login: (email: string, password: string) =>
    request<AuthSession>('/api/auth/login', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ email, password }),
    }),

  getAvailableProducts: async (token: string): Promise<Product[]> => {
    const data = await request<unknown>('/api/products/available', {}, token);
    return extractHalList<Product>(data);
  },

  scanProduct: (code: string, token: string) =>
    request<Product>(`/api/products/scan/${encodeURIComponent(code)}`, {}, token),

  openOrGetShift: async (token: string): Promise<number> => {
    try {
      const current = await request<{ id: number }>('/api/shifts/current', {}, token);
      return current.id;
    } catch {
      const opened = await request<{ id: number }>(
        '/api/shifts/open',
        {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ cashRegisterId: 1, openingAmount: 50000 }),
        },
        token
      );
      return opened.id;
    }
  },

  createSale: (
    payload: {
      cashShiftId: number;
      paymentMethod: PaymentMethod;
      dteType: DteType;
      rutReceptor?: string;
      razonSocialReceptor?: string;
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
    request<{
      id: number;
      saleNumber: string;
      subtotalNet: number;
      taxTotal: number;
      totalAmount: number;
      siiDteType: DteType;
      siiFolio: number;
      siiTrackId: string;
      siiStatus: string;
      createdAt: string;
    }>(
      '/api/sales',
      {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload),
      },
      token
    ),

  getDteXmlBySale: async (saleId: number, token: string): Promise<string> => {
    const dte = await request<{ id: number }>(`/api/dte/by-sale/${saleId}`, {}, token);
    return request<string>(`/api/dte/${dte.id}/xml`, {}, token);
  },

  getCafFolios: (token: string) => request<CafRange[]>('/api/dte/caf', {}, token),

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
};
