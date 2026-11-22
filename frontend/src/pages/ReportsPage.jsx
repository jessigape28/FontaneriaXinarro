import { useEffect, useMemo, useState } from "react";
import { useSearchParams } from "react-router-dom";
import { getSalesInvoicesReport, getSalesPaymentsReport } from "../api/reports";
import { useCustomerStore } from "../store/customerStore";
import { useSalesInvoiceStore } from "../store/salesInvoiceStore";
import SearchSelect from "../components/SearchSelect";
import { alertClass, buttonSecondary, cardClass, inputClass } from "../components/uiClasses";
import { INVOICE_STATUS_LABELS, PAYMENT_OPTION_LABELS } from "../constants/enums";
import { formatCurrency, formatDate } from "../utils/format";
import { exportExcel, exportPdf, textValue } from "../utils/exportReport";

const TABS = [
    { id: 'invoices', label: 'Facturas' },
    { id: 'payments', label: 'Pagos (cobros y vencimientos)' },
];

// Rangos de los periodos fiscales de un año: [desde, hasta].
const periodRange = (year, period) => {
    const ranges = {
        year: ['01-01', '12-31'],
        q1: ['01-01', '03-31'],
        q2: ['04-01', '06-30'],
        q3: ['07-01', '09-30'],
        q4: ['10-01', '12-31'],
    };
    const [start, end] = ranges[period];

    return [`${year}-${start}`, `${year}-${end}`];
};

const INVOICE_COLUMNS = [
    { header: 'Nº factura', key: 'number', width: 16 },
    { header: 'Fecha emisión', key: 'issueDate', type: 'date', width: 14 },
    { header: 'Cliente', key: 'customerName', width: 30 },
    { header: 'NIF/CIF', key: 'customerTaxId', width: 14 },
    { header: 'Base imponible', key: 'subtotal', type: 'money', width: 16 },
    { header: 'IVA', key: 'ivaAmount', type: 'money', width: 14 },
    { header: 'Total', key: 'total', type: 'money', width: 14 },
    { header: 'Cobrado', key: 'paidAmount', type: 'money', width: 14 },
    { header: 'Pendiente', key: 'pendingAmount', type: 'money', width: 14 },
    {
        header: 'Observaciones',
        key: 'notes',
        width: 28,
        value: (row) => [
            row.status === 'CANCELLED' ? 'Anulada' : null,
            row.rectifiedInvoiceNumber ? `Rectifica a ${row.rectifiedInvoiceNumber}` : null,
        ].filter(Boolean).join(' · '),
    },
];

const PAYMENT_COLUMNS = [
    { header: 'Nº factura', key: 'invoiceNumber', width: 16 },
    { header: 'Cliente', key: 'customerName', width: 30 },
    { header: 'Fecha emisión', key: 'issueDate', type: 'date', width: 14 },
    { header: 'Vencimiento', key: 'dueDate', type: 'date', width: 14 },
    { header: 'Importe', key: 'amount', type: 'money', width: 14 },
    { header: 'Estado', key: 'state', width: 12, value: (row) => (row.paid ? 'Cobrado' : 'Pendiente') },
    { header: 'Fecha de cobro', key: 'paymentDate', type: 'date', width: 14 },
    {
        header: 'Forma de pago',
        key: 'method',
        width: 22,
        value: (row) => PAYMENT_OPTION_LABELS[row.method] ?? '',
    },
    {
        header: 'Estado de la factura',
        key: 'invoiceStatus',
        width: 18,
        value: (row) => INVOICE_STATUS_LABELS[row.invoiceStatus] ?? '',
    },
];

export default function ReportsPage() {
    const [searchParams, setSearchParams] = useSearchParams();
    const tab = searchParams.get('tab') === 'payments' ? 'payments' : 'invoices';

    const currentYear = new Date().getFullYear();
    const [initialFrom, initialTo] = periodRange(currentYear, 'year');

    // Si se llega desde una factura (enlace "Ver cobros"), viene filtrada por ella y sin límite de
    // fechas, para que estas no la oculten.
    const arrivedFromInvoice = Boolean(searchParams.get('invoiceId'));

    const [year, setYear] = useState(String(currentYear));
    const [from, setFrom] = useState(arrivedFromInvoice ? '' : initialFrom);
    const [to, setTo] = useState(arrivedFromInvoice ? '' : initialTo);
    const [customerId, setCustomerId] = useState('');
    const [invoiceId, setInvoiceId] = useState(searchParams.get('invoiceId') ?? '');
    const [paid, setPaid] = useState('');
    const [exporting, setExporting] = useState(false);
    const [exportError, setExportError] = useState(null);
    const [result, setResult] = useState({ key: null, data: null, error: null });

    const customers = useCustomerStore((state) => state.customers);
    const fetchCustomers = useCustomerStore((state) => state.fetchCustomers);
    const salesInvoices = useSalesInvoiceStore((state) => state.salesInvoices);
    const fetchSalesInvoices = useSalesInvoiceStore((state) => state.fetchSalesInvoices);

    useEffect(() => {
        fetchCustomers();
        fetchSalesInvoices();
    }, [fetchCustomers, fetchSalesInvoices]);

    const query = useMemo(
        () => tab === 'invoices'
            ? { from, to, customerId }
            : { from, to, customerId, invoiceId, paid },
        [tab, from, to, customerId, invoiceId, paid]
    );
    const queryKey = JSON.stringify([tab, query]);

    useEffect(() => {
        let cancelled = false;
        const request = tab === 'invoices' ? getSalesInvoicesReport(query) : getSalesPaymentsReport(query);

        request
            .then((data) => {
                if (!cancelled) setResult({ key: queryKey, data, error: null });
            })
            .catch((err) => {
                console.error(err);
                if (!cancelled) {
                    setResult({
                        key: queryKey,
                        data: null,
                        error: err.response?.data?.message ?? 'No se ha podido cargar el listado',
                    });
                }
            });

        return () => {
            cancelled = true;
        };
    }, [tab, query, queryKey]);

    const loading = result.key !== queryKey;
    const data = loading ? null : result.data;
    const rows = data?.rows ?? [];
    const columns = tab === 'invoices' ? INVOICE_COLUMNS : PAYMENT_COLUMNS;

    const customerOptions = customers.map((customer) => ({
        value: customer.id,
        label: `${[customer.name, customer.surname].filter(Boolean).join(' ')} (${customer.dniCif})`,
        searchText: [customer.name, customer.surname, customer.dniCif].filter(Boolean).join(' '),
    }));

    const invoiceOptions = salesInvoices
        .filter((invoice) => invoice.number)
        .map((invoice) => ({
            value: invoice.id,
            label: invoice.number,
            detail: [invoice.customerName, invoice.customerSurname].filter(Boolean).join(' '),
            searchText: `${invoice.number} ${invoice.customerName ?? ''} ${invoice.customerSurname ?? ''}`,
        }));

    const applyPeriod = (period) => {
        const [start, end] = periodRange(year, period);

        setFrom(start);
        setTo(end);
    };

    // Texto que describe los filtros aplicados; sale en la cabecera del Excel y del PDF.
    const describeFilters = () => {
        const parts = [];

        if (from || to) {
            parts.push(`Emisión ${from ? `desde ${formatDate(from)}` : ''}${from && to ? ' ' : ''}${to ? `hasta ${formatDate(to)}` : ''}`);
        }
        if (customerId) {
            parts.push(`Cliente: ${customerOptions.find((option) => String(option.value) === customerId)?.label ?? ''}`);
        }
        if (tab === 'payments' && invoiceId) {
            parts.push(`Factura: ${invoiceOptions.find((option) => String(option.value) === invoiceId)?.label ?? ''}`);
        }
        if (tab === 'payments' && paid) {
            parts.push(paid === 'true' ? 'Solo cobrados' : 'Solo pendientes');
        }

        return parts.length > 0 ? parts.join(' · ') : 'Sin filtros';
    };

    const exportOptions = () => {
        const isInvoices = tab === 'invoices';
        const title = isInvoices ? 'Listado de facturas de venta' : 'Listado de pagos de facturas de venta';
        let subtitle = describeFilters();

        if (!isInvoices) {
            subtitle += ` · Cobrado: ${formatCurrency(data.totalPaid)} · Pendiente: ${formatCurrency(data.totalPending)}`;
        }

        return {
            fileName: `${isInvoices ? 'facturas' : 'pagos'}-${from || 'inicio'}_${to || 'hoy'}`,
            sheetName: isInvoices ? 'Facturas' : 'Pagos',
            title,
            subtitle,
            columns,
            rows,
            totals: isInvoices
                ? {
                    subtotal: data.totalSubtotal,
                    ivaAmount: data.totalIva,
                    total: data.total,
                    paidAmount: data.totalPaid,
                    pendingAmount: data.totalPending,
                }
                : null,
        };
    };

    const handleExport = async (format) => {
        setExportError(null);
        setExporting(true);

        try {
            if (format === 'excel') await exportExcel(exportOptions());
            else await exportPdf(exportOptions());
        } catch (err) {
            console.error(err);
            setExportError('No se ha podido generar el archivo');
        } finally {
            setExporting(false);
        }
    };

    return (
        <section className="space-y-6">
            <h2 className="text-2xl font-semibold">Listados</h2>

            <div className="flex gap-2 border-b border-slate-200">
                {TABS.map((item) => (
                    <button
                        key={item.id}
                        type="button"
                        onClick={() => setSearchParams({ tab: item.id })}
                        className={`-mb-px border-b-2 px-4 py-2 text-sm font-medium ${
                            tab === item.id
                                ? 'border-blue-600 text-blue-700'
                                : 'border-transparent text-slate-500 hover:text-slate-800'
                        }`}
                    >
                        {item.label}
                    </button>
                ))}
            </div>

            <div className={`${cardClass} space-y-4`}>
                <div className="flex flex-wrap items-end gap-3">
                    <div>
                        <label htmlFor="reportYear" className="block text-xs font-medium text-slate-600">Año</label>
                        <input
                            id="reportYear"
                            type="number"
                            min="2000"
                            max="2100"
                            value={year}
                            onChange={(e) => setYear(e.target.value)}
                            className={`${inputClass} w-24`}
                        />
                    </div>
                    {[['q1', '1.er trim.'], ['q2', '2.º trim.'], ['q3', '3.er trim.'], ['q4', '4.º trim.'], ['year', 'Año completo']]
                        .map(([period, label]) => (
                            <button
                                key={period}
                                type="button"
                                onClick={() => applyPeriod(period)}
                                disabled={!/^\d{4}$/.test(year)}
                                className={buttonSecondary}
                            >
                                {label}
                            </button>
                        ))}
                </div>

                <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
                    <div>
                        <label htmlFor="reportFrom" className="block text-xs font-medium text-slate-600">
                            Emitidas desde
                        </label>
                        <input
                            id="reportFrom"
                            type="date"
                            value={from}
                            onChange={(e) => setFrom(e.target.value)}
                            className={inputClass}
                        />
                    </div>
                    <div>
                        <label htmlFor="reportTo" className="block text-xs font-medium text-slate-600">
                            Emitidas hasta
                        </label>
                        <input
                            id="reportTo"
                            type="date"
                            value={to}
                            onChange={(e) => setTo(e.target.value)}
                            className={inputClass}
                        />
                    </div>

                    <div>
                        <label htmlFor="reportCustomer" className="block text-xs font-medium text-slate-600">
                            Cliente
                        </label>
                        <SearchSelect
                            id="reportCustomer"
                            options={customerOptions}
                            value={customerId}
                            onChange={setCustomerId}
                            placeholder="Todos los clientes"
                        />
                        {customerId && (
                            <button
                                type="button"
                                onClick={() => setCustomerId('')}
                                className="mt-1 text-xs font-medium text-blue-600 hover:underline"
                            >
                                Quitar cliente
                            </button>
                        )}
                    </div>

                    {tab === 'payments' && (
                        <>
                            <div>
                                <label htmlFor="reportInvoice" className="block text-xs font-medium text-slate-600">
                                    Factura concreta
                                </label>
                                <SearchSelect
                                    id="reportInvoice"
                                    options={invoiceOptions}
                                    value={invoiceId}
                                    onChange={setInvoiceId}
                                    placeholder="Todas las facturas"
                                />
                                {invoiceId && (
                                    <button
                                        type="button"
                                        onClick={() => setInvoiceId('')}
                                        className="mt-1 text-xs font-medium text-blue-600 hover:underline"
                                    >
                                        Quitar factura
                                    </button>
                                )}
                            </div>

                            <div>
                                <label htmlFor="reportPaid" className="block text-xs font-medium text-slate-600">
                                    Estado del pago
                                </label>
                                <select
                                    id="reportPaid"
                                    value={paid}
                                    onChange={(e) => setPaid(e.target.value)}
                                    className={inputClass}
                                >
                                    <option value="">Cobrados y pendientes</option>
                                    <option value="true">Solo cobrados</option>
                                    <option value="false">Solo pendientes</option>
                                </select>
                            </div>
                        </>
                    )}
                </div>
            </div>

            {result.error && !loading && <p role="alert" className={alertClass}>{result.error}</p>}
            {exportError && <p role="alert" className={alertClass}>{exportError}</p>}
            {loading && <p className="text-slate-500">Cargando...</p>}

            {data && (
                <>
                    <div className="flex flex-wrap items-center gap-3">
                        <p className="text-sm text-slate-600">
                            {rows.length} {rows.length === 1 ? 'fila' : 'filas'}
                            {tab === 'payments' && (
                                <>
                                    {' · '}Cobrado: <span className="font-medium text-green-700">{formatCurrency(data.totalPaid)}</span>
                                    {' · '}Pendiente: <span className="font-medium text-amber-700">{formatCurrency(data.totalPending)}</span>
                                </>
                            )}
                        </p>
                        <div className="ml-auto flex gap-3">
                            <button
                                type="button"
                                onClick={() => handleExport('excel')}
                                disabled={exporting || rows.length === 0}
                                className={buttonSecondary}
                            >
                                Descargar Excel
                            </button>
                            <button
                                type="button"
                                onClick={() => handleExport('pdf')}
                                disabled={exporting || rows.length === 0}
                                className={buttonSecondary}
                            >
                                Descargar PDF
                            </button>
                        </div>
                    </div>

                    {rows.length === 0 ? (
                        <p className="rounded-lg border border-dashed border-slate-300 bg-white px-4 py-10 text-center text-slate-500">
                            No hay resultados con estos filtros.
                        </p>
                    ) : (
                        <div className="overflow-x-auto rounded-lg border border-slate-200 bg-white shadow-sm">
                            <table className="min-w-full divide-y divide-slate-200 text-sm">
                                <thead className="bg-slate-50 text-left text-xs font-semibold uppercase tracking-wide text-slate-500">
                                    <tr>
                                        {columns.map((column) => (
                                            <th
                                                key={column.key}
                                                className={`px-4 py-3 ${column.type === 'money' ? 'text-right' : ''}`}
                                            >
                                                {column.header}
                                            </th>
                                        ))}
                                    </tr>
                                </thead>
                                <tbody className="divide-y divide-slate-100">
                                    {rows.map((row) => (
                                        <tr key={row.paymentId ?? row.id} className="hover:bg-slate-50">
                                            {columns.map((column) => (
                                                <td
                                                    key={column.key}
                                                    className={`px-4 py-2 text-slate-700 ${column.type === 'money' ? 'text-right' : ''}`}
                                                >
                                                    {textValue(column, row) || <span className="text-slate-300">—</span>}
                                                </td>
                                            ))}
                                        </tr>
                                    ))}
                                </tbody>
                                {tab === 'invoices' && (
                                    <tfoot className="bg-slate-50 font-semibold text-slate-900">
                                        <tr>
                                            <td className="px-4 py-3" colSpan={4}>TOTAL</td>
                                            <td className="px-4 py-3 text-right">{formatCurrency(data.totalSubtotal)}</td>
                                            <td className="px-4 py-3 text-right">{formatCurrency(data.totalIva)}</td>
                                            <td className="px-4 py-3 text-right">{formatCurrency(data.total)}</td>
                                            <td className="px-4 py-3 text-right">{formatCurrency(data.totalPaid)}</td>
                                            <td className="px-4 py-3 text-right">{formatCurrency(data.totalPending)}</td>
                                            <td></td>
                                        </tr>
                                    </tfoot>
                                )}
                            </table>
                        </div>
                    )}
                </>
            )}
        </section>
    );
}
