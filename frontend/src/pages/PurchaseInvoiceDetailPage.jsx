import { useEffect, useState } from "react";
import { Link, useParams } from "react-router-dom";
import {
    getPurchaseInvoice,
    payPurchaseInvoicePayment,
    undoPurchaseInvoicePayment,
} from "../api/purchaseInvoices";
import { formatCurrency, formatDate } from "../utils/format";
import InvoicePaymentsCard from "../components/InvoicePaymentsCard";
import { alertClass, buttonSecondary, cardClass, INVOICE_STATUS_STYLES } from "../components/uiClasses";
import { INVOICE_STATUS_LABELS, IVA_TYPE_LABELS, PAYMENT_TERM_LABELS } from "../constants/enums";

function Info({ label, children }) {
    return (
        <div>
            <dt className="text-xs font-semibold uppercase tracking-wide text-slate-500">{label}</dt>
            <dd className="mt-1 text-sm text-slate-900">
                {children || <span className="text-slate-400">—</span>}
            </dd>
        </div>
    );
}

export default function PurchaseInvoiceDetailPage() {
    const { id } = useParams();

    const [invoice, setInvoice] = useState(null);
    const [loading, setLoading] = useState(true);
    const [error, setError] = useState(null);

    useEffect(() => {
        getPurchaseInvoice(id)
            .then(setInvoice)
            .catch((err) => {
                console.error(err);
                setError(
                    err.response?.status === 404
                        ? 'La factura no existe'
                        : 'No se ha podido cargar la factura'
                );
            })
            .finally(() => setLoading(false));
    }, [id]);

    if (loading) return <p className="text-slate-500">Cargando...</p>;

    if (error) {
        return (
            <div className="space-y-4">
                <p role="alert" className={alertClass}>{error}</p>
                <Link to="/purchase-invoices" className="text-sm font-medium text-blue-600 hover:underline">
                    ← Volver a las facturas de compra
                </Link>
            </div>
        );
    }

    // El servidor guarda el pago y devuelve la factura actualizada. Si falla, la tarjeta muestra el error.
    const handlePay = async (paymentId, data) => {
        setInvoice(await payPurchaseInvoicePayment(id, paymentId, data));
    };

    const handleUndo = async (paymentId) => {
        setInvoice(await undoPurchaseInvoicePayment(id, paymentId));
    };

    const canEdit = !invoice.payments.some((payment) => payment.paid);

    return (
        <div className="mx-auto max-w-4xl space-y-6">
            <Link to="/purchase-invoices" className="text-sm font-medium text-blue-600 hover:underline">
                ← Volver a las facturas de compra
            </Link>

            <div className="flex flex-wrap items-center gap-3">
                <h2 className="text-2xl font-semibold">Factura {invoice.number}</h2>
                <span
                    className={`inline-block rounded-full px-2.5 py-0.5 text-xs font-medium ${INVOICE_STATUS_STYLES[invoice.status]}`}
                >
                    {INVOICE_STATUS_LABELS[invoice.status]}
                </span>

                {canEdit && (
                    <div className="ml-auto">
                        <Link to={`/purchase-invoices/${invoice.id}/edit`} className={buttonSecondary}>
                            Editar
                        </Link>
                    </div>
                )}
            </div>

            <section className={cardClass}>
                <dl className="grid gap-4 sm:grid-cols-3">
                    <Info label="Proveedor">{invoice.supplierName}</Info>
                    <Info label="Fecha de la factura">{formatDate(invoice.issueDate)}</Info>
                    <Info label="Plazo de pago">{PAYMENT_TERM_LABELS[invoice.paymentTerm]}</Info>
                    <Info label="Registrada por">{invoice.createdByUsername}</Info>
                    <Info label="Fecha de registro">{formatDate(invoice.createdAt)}</Info>
                    <Info label="Notas">{invoice.notes}</Info>
                </dl>
            </section>

            <section className="overflow-x-auto rounded-lg border border-slate-200 bg-white shadow-sm">
                <table className="min-w-full divide-y divide-slate-200 text-sm">
                    <thead className="bg-slate-50 text-left text-xs font-semibold uppercase tracking-wide text-slate-500">
                        <tr>
                            <th className="px-4 py-3">Descripción</th>
                            <th className="px-4 py-3 text-right">Cantidad</th>
                            <th className="px-4 py-3 text-right">Precio</th>
                            <th className="px-4 py-3">IVA</th>
                            <th className="px-4 py-3 text-right">Subtotal</th>
                        </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-100">
                        {invoice.lines.map((line) => (
                            <tr key={line.id}>
                                <td className="px-4 py-3 text-slate-900">
                                    {line.description}
                                    {line.itemName && line.itemName !== line.description && (
                                        <div className="text-xs text-slate-500">Artículo: {line.itemName}</div>
                                    )}
                                </td>
                                <td className="px-4 py-3 text-right text-slate-700">{line.quantity}</td>
                                <td className="px-4 py-3 text-right text-slate-700">{formatCurrency(line.unitPrice)}</td>
                                <td className="px-4 py-3 text-slate-600">{IVA_TYPE_LABELS[line.ivaType]}</td>
                                <td className="px-4 py-3 text-right font-medium text-slate-900">
                                    {formatCurrency(line.subtotal)}
                                </td>
                            </tr>
                        ))}
                    </tbody>
                </table>
            </section>

            <section className="ml-auto w-full max-w-xs space-y-2 text-sm">
                <div className="flex justify-between text-slate-600">
                    <span>Base imponible</span>
                    <span>{formatCurrency(invoice.subtotal)}</span>
                </div>
                <div className="flex justify-between text-slate-600">
                    <span>IVA</span>
                    <span>{formatCurrency(invoice.ivaAmount)}</span>
                </div>
                <div className="flex justify-between border-t border-slate-200 pt-2 text-base font-semibold text-slate-900">
                    <span>Total</span>
                    <span>{formatCurrency(invoice.total)}</span>
                </div>
            </section>

            <InvoicePaymentsCard
                payments={invoice.payments}
                status={invoice.status}
                mode="purchase"
                onCollect={handlePay}
                onUndo={handleUndo}
                undoNeedsReason={false}
                emptyText="Esta factura no tiene vencimientos."
                headerExtra={
                    <Link
                        to={`/reports?type=purchase&tab=payments&invoiceId=${invoice.id}`}
                        className="font-medium text-blue-600 hover:underline"
                    >
                        Listado y exportación de pagos
                    </Link>
                }
            />
        </div>
    );
}
