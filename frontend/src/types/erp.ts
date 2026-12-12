export type Role = 'ADMIN' | 'CASHIER';
export type UnitType = 'UNIT' | 'WEIGHT';
export type PaymentMethod = 'CASH' | 'DEBIT' | 'CREDIT' | 'TRANSFER';
export type DteType = 39 | 33;

export interface AuthSession {
  token: string;
  userId: number;
  email: string;
  username: string;
  fullName: string;
  role: Role;
  demoMode?: boolean;
}

export interface Product {
  productId: number;
  sku: string;
  pluCode?: string | null;
  name: string;
  unitType: UnitType;
  scannedCode: string;
  packName: string;
  conversionFactor: number;
  unitSalePrice: number;
  finalPrice: number;
  stockQuantity: number;
}

export interface CartItem {
  product: Product;
  quantity: number;
}

export interface SaleItemDetail {
  name: string;
  quantity: number;
  unitType: UnitType;
  unitPrice: number;
  lineTotal: number;
}

export interface EmittedDocument {
  saleId: number;
  saleNumber: string;
  dteType: DteType;
  folio: number;
  siiTrackId: string;
  siiStatus: string;
  paymentMethod: PaymentMethod;
  emittedAt: string;
  rutEmisor: string;
  razonSocialEmisor: string;
  giroEmisor: string;
  dirEmisor: string;
  cmnaEmisor: string;
  rutReceptor: string;
  razonSocialReceptor: string;
  giroReceptor?: string;
  dirReceptor?: string;
  cmnaReceptor?: string;
  subtotalNet: number;
  taxTotal: number;
  totalAmount: number;
  items: SaleItemDetail[];
  xmlContent: string;
}

export interface CafRange {
  dteType: number;
  dteTypeName: string;
  rangeStart: number;
  rangeEnd: number;
  currentFolio: number;
  remainingFolios: number;
  environment: string;
}

export interface XmlImportSummary {
  invoiceId: number;
  supplierRut: string;
  supplierName: string;
  folio: number;
  totalAmount: number;
  productsUpdated: number;
  productsCreated: number;
}
