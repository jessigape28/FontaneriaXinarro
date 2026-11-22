import { useEffect, useState } from "react";
import { Link, useParams } from "react-router-dom";
import { getSalesInvoice } from "../api/salesInvoices";
import { formatCurrency, formatDate } from "../utils/format";
import { alertClass, cardClass, INVOICE_STATUS_STYLES } from "../components/uiClasses";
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

export default function SalesInvoiceDetailPage() {
    const { id } = useParams();

    const [invoice, setInvoice] = useState(null);
    const [loading, setLoading] = useState(true);
    const [error, setError] = useState(null);

    useEffect(() => {
        getSalesInvoice(id)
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
                <Link to="/sales-invoices" className="text-sm font-medium text-blue-600 hover:underline">
                    ← Volver a las facturas
                </Link>
            </div>
        );
    }

    const customerName = [invoice.customerName, invoice.customerSurname].filter(Boolean).join(' ');

    return (
        <div className="mx-auto max-w-4xl space-y-6">
            <Link to="/sales-invoices" className="text-sm font-medium text-blue-600 hover:underline">
                ← Volver a las facturas
            </Link>

            <div className="flex flex-wrap items-center gap-3">
                <h2 className="text-2xl font-semibold">
                    {invoice.number ? `Factura ${invoice.number}` : 'Borrador de factura'}
                </h2>
                <span
                    className={`inline-block rounded-full px-2.5 py-0.5 text-xs font-medium ${INVOICE_STATUS_STYLES[invoice.status]}`}
                >
                    {INVOICE_STATUS_LABELS[invoice.status]}
                </span>
            </div>

            <section className={cardClass}>
                <dl className="grid gap-4 sm:grid-cols-3">
                    <Info label="Cliente">{customerName}</Info>
                    <Info label="Plazo de pago">{PAYMENT_TERM_LABELS[invoice.paymentTerm]}</Info>
                    <Info label="Creada por">{invoice.createdByUsername}</Info>
                    <Info label="Fecha de creación">{formatDate(invoice.createdAt)}</Info>
                    <Info label="Fecha de emisión">{formatDate(invoice.issueDate)}</Info>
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
                        {invoice.lines.length === 0 && (
                            <tr>
                                <td colSpan={5} className="px-4 py-6 text-center text-slate-500">
                                    Esta factura no tiene líneas.
                                </td>
                            </tr>
                        )}
                        {invoice.lines.map((line) => (
                            <tr key={line.id}>
                                <td className="px-4 py-3 text-slate-900">{line.description}</td>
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
                    <span>Subtotal</span>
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

            <section className={cardClass}>
                <h3 className="mb-4 text-base font-semibold">Pagos</h3>

                {invoice.payments.length === 0 ? (
                    <p className="text-sm text-slate-500">Todavía no hay pagos registrados.</p>
                ) : (
                    <table className="min-w-full divide-y divide-slate-200 text-sm">
                        <thead className="text-left text-xs font-semibold uppercase tracking-wide text-slate-500">
                            <tr>
                                <th className="py-2 pr-4">Vencimiento</th>
                                <th className="py-2 pr-4 text-right">Importe</th>
                                <th className="py-2 pr-4">Estado</th>
                                <th className="py-2">Fecha de pago</th>
                            </tr>
                        </thead>
                        <tbody className="divide-y divide-slate-100">
                            {invoice.payments.map((payment) => (
                                <tr key={payment.id}>
                                    <td className="py-2 pr-4 text-slate-700">{formatDate(payment.dueDate)}</td>
                                    <td className="py-2 pr-4 text-right text-slate-900">{formatCurrency(payment.amount)}</td>
                                    <td className="py-2 pr-4">
                                        {payment.paid ? (
                                            <span className="font-medium text-green-700">Pagado</span>
                                        ) : (
                                            <span className="font-medium text-amber-700">Pendiente</span>
                                        )}
                                    </td>
                                    <td className="py-2 text-slate-600">
                                        {formatDate(payment.paymentDate) || '—'}
                                    </td>
                                </tr>
                            ))}
                        </tbody>
                    </table>
                )}
            </section>
        </div>
    );
}
