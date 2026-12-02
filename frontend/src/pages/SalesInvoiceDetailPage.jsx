import { useEffect, useState } from "react";
import { Link, useNavigate, useParams } from "react-router-dom";
import {
    collectSalesInvoicePayment,
    getSalesInvoice,
    getSalesInvoiceChanges,
    issueSalesInvoice,
    rectifySalesInvoice,
    undoSalesInvoicePayment,
} from "../api/salesInvoices";
import { Download, Printer } from "lucide-react";
import { formatCurrency, formatDate, formatDateTime } from "../utils/format";
import { downloadInvoicePdf, openInvoicePdf } from "../utils/invoicePdf";
import InvoicePaymentsCard from "../components/InvoicePaymentsCard";
import { alertClass, buttonPrimary, buttonSecondary, cardClass, INVOICE_STATUS_STYLES } from "../components/uiClasses";
import { formatProvince, INVOICE_STATUS_LABELS, IVA_TYPE_LABELS, PAYMENT_TERM_LABELS } from "../constants/enums";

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

function SalesInvoiceDetail({ id }) {
    const navigate = useNavigate();

    const [invoice, setInvoice] = useState(null);
    const [loading, setLoading] = useState(true);
    const [error, setError] = useState(null);
    const [issuing, setIssuing] = useState(false);
    const [issueError, setIssueError] = useState(null);
    const [changes, setChanges] = useState([]);
    const [rectifyOpen, setRectifyOpen] = useState(false);
    const [rectifyReason, setRectifyReason] = useState('');
    const [rectifyError, setRectifyError] = useState(null);
    const [rectifying, setRectifying] = useState(false);
    const [pdfBusy, setPdfBusy] = useState(false);
    const [pdfError, setPdfError] = useState(null);

    // El historial es un extra: si falla, la factura se sigue viendo igual.
    const loadChanges = () =>
        getSalesInvoiceChanges(id)
            .then(setChanges)
            .catch((err) => console.error(err));

    useEffect(() => {
        getSalesInvoiceChanges(id)
            .then(setChanges)
            .catch((err) => console.error(err));
    }, [id]);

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

    const handleIssue = async () => {
        const confirmed = window.confirm(
            'Vas a emitir esta factura. Se le asignará el siguiente número correlativo y ' +
            'ya no podrá modificarse ni borrarse. ¿Continuar?'
        );
        if (!confirmed) return;

        setIssueError(null);
        setIssuing(true);

        try {
            // El servidor devuelve la factura ya emitida, con su número, fecha y vencimiento.
            setInvoice(await issueSalesInvoice(id));
        } catch (err) {
            setIssueError(err.response?.data?.message ?? 'No se ha podido emitir la factura');
        } finally {
            setIssuing(false);
        }
    };

    const handleRectify = async (event) => {
        event.preventDefault();
        setRectifyError(null);

        if (!rectifyReason.trim()) {
            setRectifyError('Indica el motivo de la rectificación');
            return;
        }

        const confirmed = window.confirm(
            'Se emitirá una factura rectificativa que anula esta factura por completo, con su propio ' +
            'número. Esta acción no se puede deshacer. ¿Continuar?'
        );
        if (!confirmed) return;

        setRectifying(true);

        try {
            const rectification = await rectifySalesInvoice(id, rectifyReason.trim());
            navigate(`/sales-invoices/${rectification.id}`);
        } catch (err) {
            setRectifyError(err.response?.data?.message ?? 'No se ha podido crear la factura rectificativa');
            setRectifying(false);
        }
    };

    // Los cobros se guardan en el servidor, que devuelve la factura actualizada; después se recarga el
    // historial. Si fallan, el error lo muestra la tarjeta de pagos.
    const handleCollect = async (paymentId, data) => {
        setInvoice(await collectSalesInvoicePayment(id, paymentId, data));
        loadChanges();
    };

    const handleUndo = async (paymentId, reason) => {
        setInvoice(await undoSalesInvoicePayment(id, paymentId, reason));
        loadChanges();
    };

    const handlePdf = async (action) => {
        setPdfError(null);
        setPdfBusy(true);

        try {
            await action(invoice);
        } catch (err) {
            setPdfError(err.message);
        } finally {
            setPdfBusy(false);
        }
    };

    // Se muestra el destinatario guardado en la factura (el que se imprime); las anteriores a esa función
    // no lo tienen y muestran el nombre actual del cliente.
    const customerName = invoice.billingName
        ?? [invoice.customerName, invoice.customerSurname].filter(Boolean).join(' ');
    const billingAddress = invoice.billingStreet
        ? `${invoice.billingStreet}, ${invoice.billingPostalCode} ${invoice.billingTown}` +
            (invoice.billingProvince ? ` (${formatProvince(invoice.billingProvince)})` : '')
        : null;
    const paidAmount = invoice.payments
        .filter((payment) => payment.paid)
        .reduce((sum, payment) => sum + Number(payment.amount), 0);
    // El servidor devuelve un único historial; aquí se separa en cobros y cambios de datos.
    const paymentHistory = changes.filter((entry) => entry.kind === 'PAYMENT' || entry.kind === 'PAYMENT_UNDO');
    const editHistory = changes.filter((entry) => entry.kind !== 'PAYMENT' && entry.kind !== 'PAYMENT_UNDO');
    const isRectification = invoice.rectifiedInvoiceId != null;
    const canEdit = !isRectification && (invoice.status === 'DRAFT' || invoice.status === 'PENDING');
    const canRectify = !isRectification && (invoice.status === 'PENDING' || invoice.status === 'PAID');

    return (
        <div className="mx-auto max-w-4xl space-y-6">
            <Link to="/sales-invoices" className="text-sm font-medium text-blue-600 hover:underline">
                ← Volver a las facturas
            </Link>

            <div className="flex flex-wrap items-center gap-3">
                <h2 className="text-2xl font-semibold">
                    {isRectification
                        ? `Factura rectificativa ${invoice.number}`
                        : invoice.number ? `Factura ${invoice.number}` : 'Borrador de factura'}
                </h2>
                <span
                    className={`inline-block rounded-full px-2.5 py-0.5 text-xs font-medium ${INVOICE_STATUS_STYLES[invoice.status]}`}
                >
                    {INVOICE_STATUS_LABELS[invoice.status]}
                </span>

                <div className="ml-auto flex flex-wrap gap-3">
                        <button
                            type="button"
                            onClick={() => handlePdf(openInvoicePdf)}
                            disabled={pdfBusy}
                            // En una factura emitida es la acción principal; en un borrador lo es "Emitir".
                            className={invoice.status === 'DRAFT' ? buttonSecondary : buttonPrimary}
                        >
                            <Printer size={16} aria-hidden="true" /> Imprimir / ver PDF
                        </button>
                        <button
                            type="button"
                            onClick={() => handlePdf(downloadInvoicePdf)}
                            disabled={pdfBusy}
                            className={buttonSecondary}
                        >
                            <Download size={16} aria-hidden="true" /> Descargar PDF
                        </button>
                        {canEdit && (
                            <Link to={`/sales-invoices/${invoice.id}/edit`} className={buttonSecondary}>
                                Editar
                            </Link>
                        )}
                        {canRectify && (
                            <button
                                type="button"
                                onClick={() => setRectifyOpen((open) => !open)}
                                className={buttonSecondary}
                            >
                                Crear rectificativa
                            </button>
                        )}
                        {invoice.status === 'DRAFT' && (
                            <button
                                type="button"
                                onClick={handleIssue}
                                disabled={issuing}
                                className={buttonPrimary}
                            >
                                {issuing ? 'Emitiendo...' : 'Emitir factura'}
                            </button>
                        )}
                </div>
            </div>

            {issueError && <p role="alert" className={alertClass}>{issueError}</p>}

            {pdfError && (
                <p role="alert" className={alertClass}>
                    {pdfError}.
                    {pdfError.includes('datos de la empresa') && (
                        <>
                            {' '}
                            <Link to="/company" className="font-semibold underline">Ir a Datos de la empresa</Link>
                        </>
                    )}
                </p>
            )}

            {isRectification && (
                <section className="rounded-lg border border-slate-300 bg-slate-100 p-4 text-sm text-slate-800">
                    <p>
                        Esta factura rectifica y anula por completo la factura{' '}
                        <Link
                            to={`/sales-invoices/${invoice.rectifiedInvoiceId}`}
                            className="font-medium text-blue-600 hover:underline"
                        >
                            {invoice.rectifiedInvoiceNumber}
                        </Link>
                        . Sus cantidades e importes van en negativo para compensarla.
                    </p>
                    <p className="mt-1">
                        <span className="font-medium">Motivo:</span> {invoice.rectificationReason}
                    </p>
                </section>
            )}

            {invoice.rectifiedByInvoiceId != null && (
                <section className="rounded-lg border border-red-200 bg-red-50 p-4 text-sm text-red-800">
                    Esta factura ha sido anulada por la factura rectificativa{' '}
                    <Link
                        to={`/sales-invoices/${invoice.rectifiedByInvoiceId}`}
                        className="font-medium text-blue-700 hover:underline"
                    >
                        {invoice.rectifiedByInvoiceNumber}
                    </Link>
                    .
                </section>
            )}

            {rectifyOpen && canRectify && (
                <form onSubmit={handleRectify} className="rounded-lg border border-amber-200 bg-amber-50 p-4 text-sm text-amber-900">
                    <p className="font-medium">Crear factura rectificativa</p>
                    <p className="mt-1">
                        Se emitirá una nueva factura, de la serie R-, que anula esta por completo (mismos datos,
                        cantidades e importes en negativo). Esta factura pasará a estar anulada. Si hay que volver
                        a facturar, después creas una factura nueva con los datos correctos.
                    </p>
                    {paidAmount > 0 && (
                        <p className="mt-2 font-medium text-red-700">
                            Atención: esta factura tiene {formatCurrency(paidAmount)} ya cobrados. La devolución
                            al cliente no se gestiona aquí: hay que hacerla aparte.
                        </p>
                    )}
                    <label htmlFor="rectifyReason" className="mt-3 block text-sm font-medium">
                        Motivo de la rectificación (obligatorio)
                    </label>
                    <input
                        id="rectifyReason"
                        value={rectifyReason}
                        onChange={(e) => setRectifyReason(e.target.value)}
                        maxLength={500}
                        placeholder="Ej.: error en el cliente facturado"
                        className="mt-1 w-full rounded-md border border-amber-300 bg-white px-3 py-2 text-sm"
                    />
                    {rectifyError && <p role="alert" className="mt-2 font-medium text-red-700">{rectifyError}</p>}
                    <div className="mt-3 flex gap-3">
                        <button type="submit" disabled={rectifying} className={buttonPrimary}>
                            {rectifying ? 'Creando...' : 'Emitir rectificativa'}
                        </button>
                        <button type="button" onClick={() => setRectifyOpen(false)} className={buttonSecondary}>
                            Cancelar
                        </button>
                    </div>
                </form>
            )}

            <section className={cardClass}>
                <dl className="grid gap-4 sm:grid-cols-3">
                    <Info label="Cliente">{customerName}</Info>
                    <Info label="NIF/CIF">{invoice.billingTaxId}</Info>
                    <Info label="Dirección en la factura">{billingAddress}</Info>
                    <Info label="Referencia">{invoice.reference}</Info>
                    <Info label="Plazo de pago">{PAYMENT_TERM_LABELS[invoice.paymentTerm]}</Info>
                    <Info label="Creada por">{invoice.createdByUsername}</Info>
                    <Info label="Fecha de creación">{formatDate(invoice.createdAt)}</Info>
                    <Info label="Fecha de emisión">{formatDate(invoice.issueDate)}</Info>
                    <Info label="Notas">{invoice.notes}</Info>
                </dl>
            </section>

            <section className={cardClass}>
                <h3 className="mb-3 text-base font-semibold">Trabajo realizado</h3>
                {invoice.workDescription ? (
                    <p className="whitespace-pre-line text-sm text-slate-800">{invoice.workDescription}</p>
                ) : (
                    <p className="text-sm text-slate-400">No se ha descrito el trabajo realizado.</p>
                )}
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

            <InvoicePaymentsCard
                payments={invoice.payments}
                status={invoice.status}
                mode="sales"
                onCollect={handleCollect}
                onUndo={handleUndo}
                emptyText={
                    isRectification
                        ? 'Una factura rectificativa no genera vencimientos.'
                        : 'Los vencimientos se crean al emitir la factura.'
                }
                headerExtra={
                    <Link
                        to={`/reports?tab=payments&invoiceId=${invoice.id}`}
                        className="font-medium text-blue-600 hover:underline"
                    >
                        Listado y exportación de pagos
                    </Link>
                }
            />

            {paymentHistory.length > 0 && (
                <section className={cardClass}>
                    <h3 className="mb-4 text-base font-semibold">Historial de cobros</h3>

                    <ol className="space-y-5">
                        {paymentHistory.map((entry) => (
                            <li key={entry.id} className="border-l-2 border-slate-200 pl-4">
                                <div className="text-sm font-medium text-slate-900">
                                    {formatDateTime(entry.changedAt)}
                                    <span className="font-normal text-slate-500"> · {entry.changedByUsername}</span>
                                </div>
                                <div className="mt-1 text-sm text-slate-700">
                                    {entry.changes.join(' ')}
                                </div>
                                {entry.kind === 'PAYMENT_UNDO' && (
                                    <div className="mt-1 text-sm text-slate-600">
                                        <span className="font-medium">Motivo:</span> {entry.reason}
                                    </div>
                                )}
                            </li>
                        ))}
                    </ol>
                </section>
            )}

            {editHistory.length > 0 && (
                <section className={cardClass}>
                    <h3 className="mb-4 text-base font-semibold">Historial de cambios</h3>

                    <ol className="space-y-5">
                        {editHistory.map((change) => (
                            <li key={change.id} className="border-l-2 border-slate-200 pl-4">
                                <div className="text-sm font-medium text-slate-900">
                                    {formatDateTime(change.changedAt)}
                                    <span className="font-normal text-slate-500"> · {change.changedByUsername}</span>
                                </div>
                                <div className="mt-1 text-sm text-slate-700">
                                    <span className="font-medium">Motivo:</span> {change.reason}
                                </div>
                                <ul className="mt-2 list-disc space-y-1 pl-5 text-sm text-slate-600">
                                    {change.changes.map((line, index) => (
                                        <li key={index}>{line}</li>
                                    ))}
                                </ul>
                            </li>
                        ))}
                    </ol>
                </section>
            )}
        </div>
    );
}

export default function SalesInvoiceDetailPage() {
    const { id } = useParams();

    // key={id}: al pasar de una factura a su rectificativa (misma ruta, otro id)
    // se vuelve a montar el componente y empieza con el estado limpio.
    return <SalesInvoiceDetail key={id} id={id} />;
}
