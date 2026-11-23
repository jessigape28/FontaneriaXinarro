import { Fragment, useState } from "react";
import { buttonPrimary, buttonSecondary, cardClass, inputClass } from "./uiClasses";
import { PAYMENT_OPTION_LABELS, PAYMENT_OPTIONS } from "../constants/enums";
import { formatCurrency, formatDate, todayISO } from "../utils/format";

// Mismos vencimientos y mismo funcionamiento en ventas y en compras; solo cambian las palabras.
const WORDS = {
    sales: {
        register: 'Registrar cobro',
        paid: 'Cobrado',
        paidDate: 'Fecha de cobro',
        amount: 'Importe cobrado (€)',
        undo: 'Deshacer cobro',
        undoReason: 'Motivo para deshacer el cobro (obligatorio)',
        partial: 'Si cobras menos que el importe del vencimiento, es una entrega a cuenta: el resto queda pendiente con el mismo vencimiento.',
        saveError: 'No se ha podido guardar el cobro',
    },
    purchase: {
        register: 'Registrar pago',
        paid: 'Pagado',
        paidDate: 'Fecha de pago',
        amount: 'Importe pagado (€)',
        undo: 'Deshacer pago',
        undoReason: 'Motivo para deshacer el pago (obligatorio)',
        partial: 'Si pagas menos que el importe del vencimiento, es un pago a cuenta: el resto queda pendiente con el mismo vencimiento.',
        saveError: 'No se ha podido guardar el pago',
    },
};

/**
 * Tabla de vencimientos de una factura con el registro de cobros/pagos.
 * - payments, status: los de la factura. Solo se registra sobre facturas PENDING; se deshace en PENDING o PAID.
 * - onCollect(paymentId, { amount, paymentDate, method }) y onUndo(paymentId, reason): llaman al servidor;
 *   si fallan, lanzan el error y esta tarjeta muestra el mensaje.
 * - undoNeedsReason: en ventas, deshacer exige un motivo (queda en el historial); en compras basta confirmar.
 */
export default function InvoicePaymentsCard({
    payments,
    status,
    mode,
    onCollect,
    onUndo,
    undoNeedsReason = true,
    emptyText,
    headerExtra,
}) {
    const words = WORDS[mode];

    // Formulario abierto en una fila: { paymentId, type: 'collect' | 'undo' } o null.
    const [action, setAction] = useState(null);
    const [form, setForm] = useState({ amount: '', paymentDate: '', method: '', reason: '' });
    const [error, setError] = useState(null);
    const [saving, setSaving] = useState(false);

    const paidAmount = payments
        .filter((payment) => payment.paid)
        .reduce((sum, payment) => sum + Number(payment.amount), 0);
    const pendingAmount = payments
        .filter((payment) => !payment.paid)
        .reduce((sum, payment) => sum + Number(payment.amount), 0);

    const canCollect = status === 'PENDING';
    const canManage = status === 'PENDING' || status === 'PAID';

    const openCollect = (payment) => {
        setError(null);
        setAction({ paymentId: payment.id, type: 'collect' });
        setForm({ amount: String(payment.amount), paymentDate: todayISO(), method: '', reason: '' });
    };

    const openUndo = async (payment) => {
        setError(null);

        if (undoNeedsReason) {
            setAction({ paymentId: payment.id, type: 'undo' });
            setForm({ amount: '', paymentDate: '', method: '', reason: '' });
            return;
        }

        if (!window.confirm(`¿${words.undo}? El vencimiento volverá a quedar pendiente.`)) return;

        try {
            await onUndo(payment.id);
        } catch (err) {
            setError(err.response?.data?.message ?? words.saveError);
        }
    };

    const close = () => {
        setAction(null);
        setError(null);
    };

    const handleSubmit = async (event) => {
        event.preventDefault();
        setError(null);

        if (action.type === 'collect') {
            if (!(Number(form.amount) > 0)) {
                setError('Indica un importe mayor que cero');
                return;
            }
            if (!form.method) {
                setError('Indica la forma de pago');
                return;
            }
        } else if (!form.reason.trim()) {
            setError('Indica el motivo');
            return;
        }

        setSaving(true);

        try {
            if (action.type === 'collect') {
                await onCollect(action.paymentId, {
                    amount: Number(form.amount),
                    paymentDate: form.paymentDate || null,
                    method: form.method,
                });
            } else {
                await onUndo(action.paymentId, form.reason.trim());
            }

            setAction(null);
        } catch (err) {
            setError(err.response?.data?.message ?? words.saveError);
        } finally {
            setSaving(false);
        }
    };

    return (
        <section className={cardClass}>
            <h3 className="mb-4 text-base font-semibold">Pagos</h3>

            {payments.length === 0 ? (
                <p className="text-sm text-slate-500">{emptyText}</p>
            ) : (
                <>
                    <p className="mb-4 flex flex-wrap items-center gap-x-3 text-sm text-slate-600">
                        {headerExtra && <span className="order-last ml-auto">{headerExtra}</span>}
                        <span>
                            {words.paid}: <span className="font-medium text-green-700">{formatCurrency(paidAmount)}</span>
                            {' · '}
                            Pendiente: <span className="font-medium text-amber-700">{formatCurrency(pendingAmount)}</span>
                        </span>
                    </p>

                    <div className="overflow-x-auto">
                        <table className="min-w-full divide-y divide-slate-200 text-sm">
                            <thead className="text-left text-xs font-semibold uppercase tracking-wide text-slate-500">
                                <tr>
                                    <th className="py-2 pr-4">Vencimiento</th>
                                    <th className="py-2 pr-4 text-right">Importe</th>
                                    <th className="py-2 pr-4">Estado</th>
                                    <th className="py-2 pr-4">{words.paidDate}</th>
                                    <th className="py-2 pr-4">Forma de pago</th>
                                    <th className="py-2"></th>
                                </tr>
                            </thead>
                            <tbody className="divide-y divide-slate-100">
                                {payments.map((payment) => (
                                    <Fragment key={payment.id}>
                                        <tr>
                                            <td className="py-2 pr-4 text-slate-700">{formatDate(payment.dueDate)}</td>
                                            <td className="py-2 pr-4 text-right text-slate-900">
                                                {formatCurrency(payment.amount)}
                                            </td>
                                            <td className="py-2 pr-4">
                                                {payment.paid ? (
                                                    <span className="font-medium text-green-700">{words.paid}</span>
                                                ) : (
                                                    <span className="font-medium text-amber-700">Pendiente</span>
                                                )}
                                            </td>
                                            <td className="py-2 pr-4 text-slate-600">
                                                {formatDate(payment.paymentDate) || '—'}
                                            </td>
                                            <td className="py-2 pr-4 text-slate-600">
                                                {PAYMENT_OPTION_LABELS[payment.method] ?? '—'}
                                            </td>
                                            <td className="py-2 text-right">
                                                {canCollect && !payment.paid && (
                                                    <button
                                                        type="button"
                                                        onClick={() => openCollect(payment)}
                                                        className="font-medium text-blue-600 hover:underline"
                                                    >
                                                        {words.register}
                                                    </button>
                                                )}
                                                {canManage && payment.paid && (
                                                    <button
                                                        type="button"
                                                        onClick={() => openUndo(payment)}
                                                        className="font-medium text-red-600 hover:underline"
                                                    >
                                                        Deshacer
                                                    </button>
                                                )}
                                            </td>
                                        </tr>

                                        {action?.paymentId === payment.id && (
                                            <tr>
                                                <td colSpan={6} className="pb-4">
                                                    <form
                                                        onSubmit={handleSubmit}
                                                        className="space-y-3 rounded-md border border-slate-200 bg-slate-50 p-4"
                                                    >
                                                        {action.type === 'collect' ? (
                                                            <>
                                                                <p className="text-xs text-slate-500">{words.partial}</p>
                                                                <div className="grid gap-3 sm:grid-cols-3">
                                                                    <div>
                                                                        <label htmlFor="payAmount" className="block text-xs font-medium text-slate-600">
                                                                            {words.amount}
                                                                        </label>
                                                                        <input
                                                                            id="payAmount"
                                                                            type="number"
                                                                            step="0.01"
                                                                            min="0.01"
                                                                            max={payment.amount}
                                                                            value={form.amount}
                                                                            onChange={(e) => setForm({ ...form, amount: e.target.value })}
                                                                            className={inputClass}
                                                                        />
                                                                    </div>
                                                                    <div>
                                                                        <label htmlFor="payDate" className="block text-xs font-medium text-slate-600">
                                                                            {words.paidDate}
                                                                        </label>
                                                                        <input
                                                                            id="payDate"
                                                                            type="date"
                                                                            max={todayISO()}
                                                                            value={form.paymentDate}
                                                                            onChange={(e) => setForm({ ...form, paymentDate: e.target.value })}
                                                                            className={inputClass}
                                                                        />
                                                                    </div>
                                                                    <div>
                                                                        <label htmlFor="payMethod" className="block text-xs font-medium text-slate-600">
                                                                            Forma de pago
                                                                        </label>
                                                                        <select
                                                                            id="payMethod"
                                                                            value={form.method}
                                                                            onChange={(e) => setForm({ ...form, method: e.target.value })}
                                                                            className={inputClass}
                                                                        >
                                                                            <option value="">Selecciona...</option>
                                                                            {PAYMENT_OPTIONS.map((option) => (
                                                                                <option key={option.value} value={option.value}>
                                                                                    {option.label}
                                                                                </option>
                                                                            ))}
                                                                        </select>
                                                                    </div>
                                                                </div>
                                                            </>
                                                        ) : (
                                                            <div>
                                                                <label htmlFor="undoReason" className="block text-xs font-medium text-slate-600">
                                                                    {words.undoReason}
                                                                </label>
                                                                <input
                                                                    id="undoReason"
                                                                    value={form.reason}
                                                                    onChange={(e) => setForm({ ...form, reason: e.target.value })}
                                                                    maxLength={500}
                                                                    placeholder="Ej.: se registró en la factura equivocada"
                                                                    className={inputClass}
                                                                />
                                                            </div>
                                                        )}

                                                        {error && (
                                                            <p role="alert" className="text-sm font-medium text-red-700">{error}</p>
                                                        )}

                                                        <div className="flex gap-3">
                                                            <button type="submit" disabled={saving} className={buttonPrimary}>
                                                                {saving
                                                                    ? 'Guardando...'
                                                                    : action.type === 'collect' ? words.register : words.undo}
                                                            </button>
                                                            <button type="button" onClick={close} className={buttonSecondary}>
                                                                Cancelar
                                                            </button>
                                                        </div>
                                                    </form>
                                                </td>
                                            </tr>
                                        )}
                                    </Fragment>
                                ))}
                            </tbody>
                        </table>
                    </div>

                    {/* Error de una acción que no abre formulario (deshacer en compras). */}
                    {error && !action && (
                        <p role="alert" className="mt-3 text-sm font-medium text-red-700">{error}</p>
                    )}
                </>
            )}
        </section>
    );
}
