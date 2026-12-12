import { useState } from 'react';
import { erpApi } from '../api/erpApi';
import type { AuthSession, CashRegister, CashShift, SaleRecord } from '../types/erp';
import { formatClp, formatDateTime } from '../utils/format';

interface Props {
  session: AuthSession;
  currentShift: CashShift | null;
  registers: CashRegister[];
  sales: SaleRecord[];
  onShiftOpened: (shift: CashShift) => void;
  onShiftClosed: (closedShift: CashShift) => void;
}

export function ShiftControlBar({
  session,
  currentShift,
  registers,
  sales,
  onShiftOpened,
  onShiftClosed,
}: Props) {
  const [openModal, setOpenModal] = useState(false);
  const [closeModal, setCloseModal] = useState(false);
  const [closedReceipt, setClosedReceipt] = useState<CashShift | null>(null);

  const [selectedRegisterId, setSelectedRegisterId] = useState<number>(registers[0]?.id ?? 1);
  const [openingAmount, setOpeningAmount] = useState('50000');
  const [closingAmount, setClosingAmount] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const shiftCashSales = currentShift
    ? sales
        .filter(
          (s) =>
            s.cashShiftId === currentShift.id &&
            s.paymentMethod === 'CASH' &&
            s.status !== 'CANCELLED'
        )
        .reduce((sum, s) => sum + s.totalAmount, 0)
    : 0;

  const shiftTotalSales = currentShift
    ? sales
        .filter((s) => s.cashShiftId === currentShift.id && s.status !== 'CANCELLED')
        .reduce((sum, s) => sum + s.totalAmount, 0)
    : 0;

  const estimatedExpected = currentShift ? currentShift.openingAmount + shiftCashSales : 0;
  const countedNumber = Number(closingAmount);
  const liveDiff = !Number.isNaN(countedNumber) && closingAmount.trim() !== ''
    ? countedNumber - estimatedExpected
    : null;

  const handleOpenShift = async (e: React.FormEvent) => {
    e.preventDefault();
    setBusy(true);
    setError(null);
    try {
      const amount = Number(openingAmount);
      if (Number.isNaN(amount) || amount < 0) throw new Error('Ingresa un monto de apertura válido.');
      const reg = registers.find((r) => r.id === selectedRegisterId) || registers[0];

      let opened: CashShift;
      if (session.demoMode) {
        opened = {
          id: Date.now(),
          cashRegisterId: reg?.id ?? 1,
          cashRegisterCode: reg?.code ?? 'CAJA-01',
          userId: session.userId,
          openedAt: new Date().toISOString(),
          openingAmount: amount,
          status: 'OPEN',
        };
      } else {
        opened = await erpApi.openShift(selectedRegisterId, amount, session.token);
      }
      onShiftOpened(opened);
      setOpenModal(false);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Error abriendo turno de caja');
    } finally {
      setBusy(false);
    }
  };

  const handleCloseShift = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!currentShift) return;
    setBusy(true);
    setError(null);
    try {
      const amount = Number(closingAmount);
      if (Number.isNaN(amount) || amount < 0) throw new Error('Ingresa el efectivo contado físicamente.');

      let closed: CashShift;
      if (session.demoMode) {
        closed = {
          ...currentShift,
          closedAt: new Date().toISOString(),
          expectedAmount: estimatedExpected,
          closingAmount: amount,
          status: 'CLOSED',
        };
      } else {
        closed = await erpApi.closeShift(currentShift.id, amount, session.token);
      }
      onShiftClosed(closed);
      setCloseModal(false);
      setClosedReceipt(closed);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Error cerrando turno de caja');
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <div className={`shift-banner ${currentShift ? 'shift-open' : 'shift-closed'}`}>
        {currentShift ? (
          <>
            <div className="shift-info">
              <span className="badge badge-green">TURNO ABIERTO</span>
              <strong className="mono">{currentShift.cashRegisterCode}</strong>
              <span style={{ color: 'var(--ink-500)', fontSize: 12 }}>
                Turno #{currentShift.id} · Apertura {formatDateTime(currentShift.openedAt)}
              </span>
            </div>
            <div className="shift-metrics">
              <span>
                Fondo Inicial: <strong className="mono">{formatClp(currentShift.openingAmount)}</strong>
              </span>
              <span>
                Efectivo Esperado: <strong className="mono" style={{ color: 'var(--hero)' }}>{formatClp(estimatedExpected)}</strong>
              </span>
              <span>
                Ventas Turno: <strong className="mono">{formatClp(shiftTotalSales)}</strong>
              </span>
              <button
                type="button"
                className="btn btn-secondary btn-sm"
                onClick={() => {
                  setError(null);
                  setClosingAmount(String(Math.round(estimatedExpected)));
                  setCloseModal(true);
                }}
              >
                Cuadratura y Cerrar Turno
              </button>
            </div>
          </>
        ) : (
          <>
            <div className="shift-info">
              <span className="badge badge-amber">SIN TURNO ABIERTO</span>
              <span style={{ fontSize: 13, fontWeight: 600 }}>
                Abre un turno de caja indicando el fondo inicial para comenzar a cobrar en POS.
              </span>
            </div>
            <button
              type="button"
              className="btn btn-primary btn-sm"
              onClick={() => {
                setError(null);
                setSelectedRegisterId(registers[0]?.id ?? 1);
                setOpenModal(true);
              }}
            >
              Abrir Turno de Caja
            </button>
          </>
        )}
      </div>

      {closedReceipt && (
        <div className="alert alert-success" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 12, flexWrap: 'wrap' }}>
          <div>
            <strong>Turno #{closedReceipt.id} ({closedReceipt.cashRegisterCode}) cerrado correctamente.</strong>{' '}
            Esperado: <span className="mono">{formatClp(closedReceipt.expectedAmount ?? 0)}</span> · Contado:{' '}
            <span className="mono">{formatClp(closedReceipt.closingAmount ?? 0)}</span> · Diferencia:{' '}
            <strong className="mono">
              {formatClp((closedReceipt.closingAmount ?? 0) - (closedReceipt.expectedAmount ?? 0))}
            </strong>
          </div>
          <button type="button" className="btn btn-secondary btn-sm" onClick={() => setClosedReceipt(null)}>
            Ocultar
          </button>
        </div>
      )}

      {/* Modal Abrir Turno */}
      {openModal && (
        <div className="modal-backdrop" role="dialog" aria-modal="true">
          <div className="modal-card">
            <div className="modal-header">
              <h3>Apertura de Turno de Caja</h3>
              <button type="button" className="btn btn-secondary btn-sm" onClick={() => setOpenModal(false)}>Cerrar</button>
            </div>
            {error && <div className="alert alert-error">{error}</div>}
            <form onSubmit={handleOpenShift}>
              <div className="field" style={{ marginBottom: 12 }}>
                <label htmlFor="shift-register">Caja Registradora</label>
                <select
                  id="shift-register"
                  value={selectedRegisterId}
                  onChange={(e) => setSelectedRegisterId(Number(e.target.value))}
                >
                  {registers.map((r) => (
                    <option key={r.id} value={r.id}>
                      {r.code} — {r.name}
                    </option>
                  ))}
                </select>
              </div>
              <div className="field">
                <label htmlFor="shift-opening">Fondo Inicial en Efectivo (CLP) *</label>
                <input
                  id="shift-opening"
                  type="number"
                  min="0"
                  step="100"
                  required
                  value={openingAmount}
                  onChange={(e) => setOpeningAmount(e.target.value)}
                />
              </div>
              <div className="modal-actions">
                <button type="button" className="btn btn-secondary" onClick={() => setOpenModal(false)}>Cancelar</button>
                <button type="submit" className="btn btn-primary" disabled={busy}>
                  {busy ? 'Abriendo...' : 'Confirmar Apertura'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* Modal Cuadratura y Cierre de Turno */}
      {closeModal && currentShift && (
        <div className="modal-backdrop" role="dialog" aria-modal="true">
          <div className="modal-card">
            <div className="modal-header">
              <h3>Cuadratura y Cierre — {currentShift.cashRegisterCode}</h3>
              <button type="button" className="btn btn-secondary btn-sm" onClick={() => setCloseModal(false)}>Cerrar</button>
            </div>
            {error && <div className="alert alert-error">{error}</div>}

            <div className="totals-box mono">
              <div className="totals-row">
                <span>Fondo Inicial</span>
                <span>{formatClp(currentShift.openingAmount)}</span>
              </div>
              <div className="totals-row">
                <span>Ventas en Efectivo (vigentes)</span>
                <span>{formatClp(shiftCashSales)}</span>
              </div>
              <div className="totals-row grand">
                <span>Efectivo Esperado en Gaveta</span>
                <span>{formatClp(estimatedExpected)}</span>
              </div>
            </div>

            <form onSubmit={handleCloseShift}>
              <div className="field" style={{ marginBottom: 12 }}>
                <label htmlFor="shift-closing">Efectivo Contado Físicamente (CLP) *</label>
                <input
                  id="shift-closing"
                  type="number"
                  min="0"
                  step="10"
                  required
                  value={closingAmount}
                  onChange={(e) => setClosingAmount(e.target.value)}
                />
              </div>

              {liveDiff !== null && (
                <div className={`alert ${liveDiff === 0 ? 'alert-success' : 'alert-error'}`}>
                  {liveDiff === 0
                    ? 'Cuadratura exacta ($0 de diferencia).'
                    : liveDiff > 0
                      ? `Sobrante de caja: +${formatClp(liveDiff)}`
                      : `Faltante de caja: ${formatClp(liveDiff)}`}
                </div>
              )}

              <div className="modal-actions">
                <button type="button" className="btn btn-secondary" onClick={() => setCloseModal(false)}>Cancelar</button>
                <button type="submit" className="btn btn-primary" disabled={busy}>
                  {busy ? 'Cerrando turno...' : 'Confirmar Cierre de Turno'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </>
  );
}
