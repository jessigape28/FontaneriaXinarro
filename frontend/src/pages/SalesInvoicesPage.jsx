import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { useSalesInvoiceStore } from "../store/salesInvoiceStore";
import { normalize } from "../utils/text";
import { daysSince, formatCurrency, formatDate } from "../utils/format";
import { alertClass, INVOICE_STATUS_STYLES, inputClass, buttonPrimary, tableCardClass, tableHeadClass } from "../components/uiClasses";
import { Eye, Pencil, Plus, Printer, Trash2 } from "lucide-react";
import { openInvoicePdf } from "../utils/invoicePdf";
import ClickableRow from "../components/ClickableRow";
import PageHeader from "../components/PageHeader";
import { IconButton, IconLink } from "../components/RowActions";
import SearchInput from "../components/SearchInput";
import { INVOICE_STATUS_LABELS } from "../constants/enums";

// Regla propia del negocio: un borrador no debería pasar de 15 días sin emitirse.
const DRAFT_MAX_DAYS = 15;

// Valor especial del filtro: no es un estado de la factura, sino "pendiente con algún vencimiento pasado".
const OVERDUE = 'OVERDUE';

// Una factura al contado vence el mismo día que se emite: no tiene plazo, así que nunca se marca como vencida.
const hasDueDate = (invoice) => invoice.nextDueDate != null && invoice.paymentTerm !== 'CASH';

const isOverdue = (invoice) =>
    invoice.status === 'PENDING' && hasDueDate(invoice) && daysSince(invoice.nextDueDate) > 0;

export default function SalesInvoicesPage() {

    const salesInvoices = useSalesInvoiceStore((state) => state.salesInvoices);
    const loading = useSalesInvoiceStore((state) => state.loading);
    const error = useSalesInvoiceStore((state) => state.error);
    const fetchSalesInvoices = useSalesInvoiceStore((state) => state.fetchSalesInvoices);
    const removeSalesInvoice = useSalesInvoiceStore((state) => state.removeSalesInvoice);

    const [search, setSearch] = useState('');
    const [statusFilter, setStatusFilter] = useState('');
    const [actionError, setActionError] = useState(null);

    useEffect(() => {
        fetchSalesInvoices();
    }, [fetchSalesInvoices]);

    const searchWord = normalize(search.trim());

    const filtered = salesInvoices.filter((invoice) => {
        if (statusFilter === OVERDUE) {
            if (!isOverdue(invoice)) return false;
        } else if (statusFilter && invoice.status !== statusFilter) {
            return false;
        }

        const fields = [
            invoice.number,
            invoice.rectifiedInvoiceNumber,
            invoice.reference,
            invoice.customerName,
            invoice.customerSurname,
        ];

        return fields.some((value) => normalize(value).includes(searchWord));
    });

    const handlePrint = async (invoice) => {
        setActionError(null);

        try {
            await openInvoicePdf(invoice);
        } catch (err) {
            setActionError(err.message);
        }
    };

    const handleDelete = async (invoice) => {
        if (!window.confirm('¿Borrar este borrador? Esta acción no se puede deshacer.'))
            return;

        setActionError(null);

        try {
            await removeSalesInvoice(invoice.id);
        } catch (err) {
            setActionError(err.response?.data?.message ?? 'No se ha podido borrar la factura');
        }
    };

    return (
        <section>
            <PageHeader
                title="Facturas de venta"
                subtitle="Facturas emitidas y borradores. Haz clic en una fila para abrirla."
                action={
                    <Link to="/sales-invoices/new" className={buttonPrimary}>
                        <Plus size={18} aria-hidden="true" /> Nueva factura
                    </Link>
                }
            />

            <div className="mb-4 flex flex-wrap gap-3">
                <SearchInput value={search} onChange={setSearch} placeholder="Buscar por número o cliente" className="max-w-md sm:w-80" />
                <select
                    value={statusFilter}
                    onChange={(e) => setStatusFilter(e.target.value)}
                    aria-label="Filtrar por estado"
                    className={`${inputClass} max-w-xs`}
                >
                    <option value="">Todos los estados</option>
                    {Object.entries(INVOICE_STATUS_LABELS).map(([value, label]) => (
                        <option key={value} value={value}>{label}</option>
                    ))}
                    <option value={OVERDUE}>Vencidas (pendientes de cobro)</option>
                </select>
            </div>

            {loading && <p className="text-slate-500">Cargando...</p>}
            {error && <p role="alert" className={alertClass}>{error}</p>}
            {actionError && <p role="alert" className={`${alertClass} mb-4`}>{actionError}</p>}

            {!loading && !error && filtered.length === 0 && (
                <p className="rounded-lg border border-dashed border-slate-300 bg-white px-4 py-10 text-center text-slate-500">
                    {salesInvoices.length === 0
                        ? 'Todavía no hay facturas de venta.'
                        : 'Ninguna factura coincide con la búsqueda.'}
                </p>
            )}

            {filtered.length > 0 && (
                <div className={tableCardClass}>
                    <table className="min-w-full divide-y divide-slate-200 text-sm">
                        <thead className={tableHeadClass}>
                            <tr>
                                <th className="px-4 py-3">Factura</th>
                                <th className="px-4 py-3">Cliente</th>
                                <th className="px-4 py-3 text-right">Total</th>
                                <th className="px-4 py-3">Estado</th>
                                <th className="hidden px-4 py-3 xl:table-cell">Creada por</th>
                                <th className="px-4 py-3">Acciones</th>
                            </tr>
                        </thead>
                        <tbody className="divide-y divide-slate-100">
                            {filtered.map((invoice) => {
                                const isDraft = invoice.status === 'DRAFT';
                                const draftDays = isDraft ? daysSince(invoice.createdAt) : 0;
                                // Se puede editar un borrador, o una emitida sin cobros ni rectificativa (con motivo, en el formulario).
                                const canEdit = isDraft || (invoice.status === 'PENDING'
                                    && !invoice.rectifiedInvoiceNumber
                                    && Number(invoice.pendingAmount) === Number(invoice.total));

                                return (
                                    <ClickableRow key={invoice.id} to={`/sales-invoices/${invoice.id}`}>
                                        <td className="px-4 py-3 align-top">
                                            <div className="font-medium text-slate-900">
                                                {invoice.number ?? <span className="text-slate-400">Sin número</span>}
                                            </div>
                                            {invoice.rectifiedInvoiceNumber && (
                                                <div className="text-xs font-medium text-slate-600">
                                                    Rectifica a {invoice.rectifiedInvoiceNumber}
                                                </div>
                                            )}
                                            {invoice.reference && (
                                                <div className="text-xs font-medium text-slate-600">
                                                    Ref. {invoice.reference}
                                                </div>
                                            )}
                                            <div className="text-xs text-slate-500">
                                                {isDraft
                                                    ? `Creada el ${formatDate(invoice.createdAt)}`
                                                    : `Emitida el ${formatDate(invoice.issueDate)}`}
                                            </div>
                                        </td>

                                        <td className="px-4 py-3 align-top text-slate-700">
                                            {[invoice.customerName, invoice.customerSurname].filter(Boolean).join(' ')}
                                        </td>

                                        <td className="px-4 py-3 text-right align-top font-medium text-slate-900">
                                            {formatCurrency(invoice.total)}
                                        </td>

                                        <td className="px-4 py-3 align-top">
                                            <span
                                                className={`inline-block rounded-full px-2.5 py-0.5 text-xs font-medium ${INVOICE_STATUS_STYLES[invoice.status]}`}
                                            >
                                                {INVOICE_STATUS_LABELS[invoice.status]}
                                            </span>
                                            {invoice.status === 'PENDING' && (
                                                <div className="mt-1 text-xs text-slate-600">
                                                    {invoice.pendingAmount < invoice.total && (
                                                        <div>Pendiente: {formatCurrency(invoice.pendingAmount)}</div>
                                                    )}
                                                    {hasDueDate(invoice) && (
                                                        isOverdue(invoice) ? (
                                                            <div className="font-medium text-red-600">
                                                                Vencida hace {daysSince(invoice.nextDueDate)} días
                                                            </div>
                                                        ) : (
                                                            <div>Vence el {formatDate(invoice.nextDueDate)}</div>
                                                        )
                                                    )}
                                                </div>
                                            )}
                                            {draftDays > DRAFT_MAX_DAYS && (
                                                <div className="mt-1 text-xs font-medium text-red-600">
                                                    {draftDays} días sin emitir
                                                </div>
                                            )}
                                        </td>

                                        <td className="hidden xl:table-cell px-4 py-3 align-top text-slate-500">
                                            {invoice.createdByUsername}
                                        </td>

                                        <td className="px-4 py-3 align-top">
                                            <div className="flex items-center gap-1">
                                                <IconLink icon={Eye} label="Ver" tone="primary" to={`/sales-invoices/${invoice.id}`} />
                                                <IconButton icon={Printer} label="Imprimir / ver PDF" onClick={() => handlePrint(invoice)} />
                                                {canEdit && (
                                                    <IconLink icon={Pencil} label="Editar" to={`/sales-invoices/${invoice.id}/edit`} />
                                                )}
                                                {isDraft && (
                                                    <IconButton icon={Trash2} label="Borrar" tone="danger" onClick={() => handleDelete(invoice)} />
                                                )}
                                            </div>
                                        </td>
                                    </ClickableRow>
                                );
                            })}
                        </tbody>
                    </table>
                </div>
            )}
        </section>
    );
}
