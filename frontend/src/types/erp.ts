export type Role = 'ADMIN' | 'CASHIER';
export type UnitType = 'UNIT' | 'WEIGHT';
export type PaymentMethod = 'CASH' | 'DEBIT' | 'CREDIT' | 'TRANSFER' | 'MIXED' | 'JUNAEB';
export type JunaebProvider = 'EDENRED' | 'PLUXEE' | 'SODEXO' | 'AMIPASS';
export type DteType = 39 | 33 | 61 | 0;
export type SaleStatus = 'COMPLETED' | 'CANCELLED';
export type ShiftStatus = 'OPEN' | 'CLOSED';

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

export interface CreateBarcodePayload {
  barcode: string;
  packName: string;
  conversionFactor: number;
  overrideSalePrice?: number | null;
  isPrimary: boolean;
}

export interface CreateProductPayload {
  categoryId?: number | null;
  sku?: string | null;
  pluCode?: string | null;
  name: string;
  description?: string | null;
  unitType: UnitType;
  costPrice: number;
  salePrice: number;
  stockQuantity: number;
  minStock: number;
  barcodes: CreateBarcodePayload[];
}

export interface UpdateProductPayload {
  categoryId?: number | null;
  name: string;
  description?: string | null;
  unitType: UnitType;
  costPrice?: number;
  salePrice: number;
  minStock?: number;
}

export interface CartItem {
  product: Product;
  quantity: number;
}

export interface SaleItemDetail {
  id?: number;
  productId?: number;
  barcodeScanned?: string | null;
  name: string;
  quantity: number;
  conversionFactor?: number;
  unitType: UnitType;
  unitPrice: number;
  discountAmount?: number;
  taxAmount?: number;
  lineTotal: number;
}

export interface SaleRecord {
  id: number;
  cashShiftId: number;
  userId: number;
  saleNumber: string;
  subtotalNet: number;
  taxTotal: number;
  totalAmount: number;
  paymentMethod: PaymentMethod;
  siiDteType: DteType;
  siiFolio?: number | null;
  siiTrackId?: string | null;
  siiStatus: string;
  status: SaleStatus;
  cancelledAt?: string | null;
  cancelledBy?: number | null;
  cancellationReason?: string | null;
  creditNoteFolio?: number | null;
  creditNoteTrackId?: string | null;
  creditNoteStatus?: string | null;
  junaebVoucherCode?: string | null;
  junaebProvider?: string | null;
  junaebBeneficiaryRut?: string | null;
  junaebCardLast4?: string | null;
  createdAt: string;
  items: Array<{
    id: number;
    productId: number;
    barcodeScanned?: string | null;
    productName: string;
    unitType: UnitType;
    quantity: number;
    conversionFactor: number;
    unitPrice: number;
    discountAmount: number;
    taxAmount: number;
    lineTotal: number;
  }>;
}

export interface DteDocumentRecord {
  id: number;
  saleId?: number | null;
  dteType: DteType;
  dteTypeName: string;
  folio: number;
  rutEmisor: string;
  rutReceptor: string;
  razonSocialReceptor: string;
  montoNeto: number;
  montoIva: number;
  montoTotal: number;
  siiTrackId: string;
  siiStatus: string;
  siiGlosa?: string | null;
  emittedAt: string;
  refDteType?: number | null;
  refFolio?: number | null;
  refDate?: string | null;
  refCodRef?: number | null;
  refReason?: string | null;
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
  refDteType?: number | null;
  refFolio?: number | null;
  refDate?: string | null;
  refCodRef?: number | null;
  refReason?: string | null;
  junaebVoucherCode?: string | null;
  junaebProvider?: string | null;
  junaebBeneficiaryRut?: string | null;
  junaebCardLast4?: string | null;
}

export interface CafRange {
  id?: number;
  dteType: number;
  dteTypeName: string;
  rangeStart: number;
  rangeEnd: number;
  currentFolio: number;
  remainingFolios: number;
  environment: string;
  active?: boolean;
  rutEmisor?: string | null;
  authorizationDate?: string | null;
  hasCafXml?: boolean;
}

export interface SiiConfigStatus {
  provider: string;
  httpProvider: string;
  apiUrl: string;
  rutEmisor: string;
  razonSocial: string;
  certificateConfigured: boolean;
  certificateSubject?: string | null;
  certificateIssuer?: string | null;
  certificateValidUntil?: string | null;
  certificateValidNow: boolean;
}

export interface CashRegister {
  id: number;
  code: string;
  name: string;
  isActive: boolean;
}

export interface CashShift {
  id: number;
  cashRegisterId: number;
  cashRegisterCode: string;
  userId: number;
  openedAt: string;
  closedAt?: string | null;
  openingAmount: number;
  expectedAmount?: number | null;
  closingAmount?: number | null;
  status: ShiftStatus;
}

export interface ExpiringBatch {
  batchId: number;
  productId: number;
  productSku?: string | null;
  productName: string;
  batchNumber: string;
  expirationDate?: string | null;
  daysUntilExpiration?: number | null;
  expired: boolean;
  initialQuantity: number;
  currentQuantity: number;
  costPrice?: number | null;
  receivedAt?: string | null;
}

export interface CreateBatchPayload {
  productId: number;
  batchNumber: string;
  expirationDate?: string | null;
  quantity: number;
  costPrice?: number | null;
}

export interface XmlImportSummary {
  invoiceId: number;
  supplierRut: string;
  supplierName: string;
  dteType?: number;
  folio: number;
  issueDate?: string | null;
  netAmount?: number;
  taxAmount?: number;
  totalAmount: number;
  productsUpdated: number;
  productsCreated: number;
  importedAt?: string;
}

export interface SupplierSummary {
  supplierRut: string;
  supplierName: string;
  invoiceCount: number;
  totalNetAmount: number;
  totalTaxAmount: number;
  totalAmount: number;
  totalItemsProcessed: number;
  lastInvoiceDate?: string | null;
  lastImportedAt?: string | null;
  folios: number[];
}

export interface ProductMarginItem {
  productId: number;
  sku?: string | null;
  name: string;
  unitType: UnitType;
  stockQuantity: number;
  salePrice: number;
  netSalePrice: number;
  lastInvoiceCost?: number | null;
  lastInvoiceFolio?: number | null;
  lastSupplierName?: string | null;
  effectiveCost: number;
  costSource: 'XML_INVOICE' | 'CATALOG' | string;
  unitMarginAmount: number;
  unitMarginPercent: number;
  netMarginAmount: number;
  netMarginPercent: number;
  estimatedStockProfit: number;
}

export interface MarginReport {
  totalProductsAnalyzed: number;
  productsWithXmlCost: number;
  averageMarginPercent: number;
  totalEstimatedStockValue: number;
  totalEstimatedStockCost: number;
  totalEstimatedGrossProfit: number;
  items: ProductMarginItem[];
}

export interface DailySalesSummary {
  totalSalesCount: number;
  totalNetAmount: number;
  totalTaxAmount: number;
  totalGrossAmount: number;
  totalsByPaymentMethod: Record<string, number>;
}

export interface InventorySummary {
  requestedByUserId: number;
  totalAvailableProducts: number;
  unitProductsCount: number;
  weightProductsCount: number;
  totalStockUnits: number;
  estimatedInventoryValue: number;
}

export interface ErpOverview {
  profile: {
    id: number;
    email: string;
    username: string;
    fullName: string;
    role: string;
    isActive: boolean;
  };
  inventorySummary: InventorySummary;
  lowStockAlerts: Product[];
  expiringBatches: ExpiringBatch[];
  dailySalesSummary: DailySalesSummary;
  cafFolios: CafRange[];
}
