import { useEffect, useMemo, useState } from "react";
import { useSearchParams } from "react-router-dom";
import {
    getPurchaseInvoicesReport,
    getPurchasePaymentsReport,
    getSalesInvoicesReport,
    getSalesPaymentsReport,
} from "../api/reports";
import { useCustomerStore } from "../store/customerStore";
import { usePurchaseInvoiceStore } from "../store/purchaseInvoiceStore";
import { useSalesInvoiceStore } from "../store/salesInvoiceStore";
import { useSupplierStore } from "../store/supplierStore";
import ClickableRow from "../components/ClickableRow";
import SearchSelect from "../components/SearchSelect";
import { alertClass, buttonSecondary, cardClass, inputClass } from "../components/uiClasses";
import { INVOICE_STATUS_LABELS, IVA_TYPE_LABELS, PAYMENT_OPTION_LABELS } from "../constants/enums";
import { formatCurrency, formatDate } from "../utils/format";
import { exportExcel, exportPdf, textValue } from "../utils/exportReport";

const TABS = [
    { id: 'invoices', label: 'Facturas' },
    { id: 'payments', label: 'Pagos (vencimientos)' },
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

const statusLabel = (row) => INVOICE_STATUS_LABELS[row.invoiceStatus] ?? '';
const methodLabel = (row) => PAYMENT_OPTION_LABELS[row.method] ?? '';

const SALES_INVOICE_COLUMNS = [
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

const PURCHASE_INVOICE_COLUMNS = [
    { header: 'Nº factura proveedor', key: 'number', width: 20 },
    { header: 'Fecha factura', key: 'issueDate', type: 'date', width: 14 },
    { header: 'Proveedor', key: 'supplierName', width: 30 },
    { header: 'CIF', key: 'supplierTaxId', width: 14 },
    { header: 'Base imponible', key: 'subtotal', type: 'money', width: 16 },
    { header: 'IVA soportado', key: 'ivaAmount', type: 'money', width: 16 },
    { header: 'Total', key: 'total', type: 'money', width: 14 },
    { header: 'Pagado', key: 'paidAmount', type: 'money', width: 14 },
    { header: 'Pendiente', key: 'pendingAmount', type: 'money', width: 14 },
];

const SALES_PAYMENT_COLUMNS = [
    { header: 'Nº factura', key: 'invoiceNumber', width: 16 },
    { header: 'Cliente', key: 'customerName', width: 30 },
    { header: 'Fecha emisión', key: 'issueDate', type: 'date', width: 14 },
    { header: 'Vencimiento', key: 'dueDate', type: 'date', width: 14 },
    { header: 'Importe', key: 'amount', type: 'money', width: 14 },
    { header: 'Estado', key: 'state', width: 12, value: (row) => (row.paid ? 'Cobrado' : 'Pendiente') },
    { header: 'Fecha de cobro', key: 'paymentDate', type: 'date', width: 14 },
    { header: 'Forma de pago', key: 'method', width: 22, value: methodLabel },
    { header: 'Estado de la factura', key: 'invoiceStatus', width: 18, value: statusLabel },
];

const PURCHASE_PAYMENT_COLUMNS = [
    { header: 'Nº factura proveedor', key: 'invoiceNumber', width: 20 },
    { header: 'Proveedor', key: 'supplierName', width: 30 },
    { header: 'Fecha factura', key: 'issueDate', type: 'date', width: 14 },
    { header: 'Vencimiento', key: 'dueDate', type: 'date', width: 14 },
    { header: 'Importe', key: 'amount', type: 'money', width: 14 },
    { header: 'Estado', key: 'state', width: 12, value: (row) => (row.paid ? 'Pagado' : 'Pendiente') },
    { header: 'Fecha de pago', key: 'paymentDate', type: 'date', width: 14 },
    { header: 'Forma de pago', key: 'method', width: 22, value: methodLabel },
    { header: 'Estado de la factura', key: 'invoiceStatus', width: 18, value: statusLabel },
];

// Todo lo que cambia entre el listado de ventas y el de compras.
const CONFIG = {
    sales: {
        label: 'Ventas',
        party: 'Cliente',
        partyParam: 'customerId',
        allParties: 'Todos los clientes',
        dateWord: 'Emitidas',
        dateDescription: 'Emisión',
        paidWord: 'cobrados',
        paidTotalWord: 'Cobrado',
        invoicesTitle: 'Listado de facturas de venta',
        paymentsTitle: 'Listado de pagos de facturas de venta',
        filePrefix: 'ventas',
        invoicesApi: getSalesInvoicesReport,
        paymentsApi: getSalesPaymentsReport,
        invoiceColumns: SALES_INVOICE_COLUMNS,
        paymentColumns: SALES_PAYMENT_COLUMNS,
    },
    purchase: {
        label: 'Compras',
        party: 'Proveedor',
        partyParam: 'supplierId',
        allParties: 'Todos los proveedores',
        dateWord: 'Con fecha',
        dateDescription: 'Fecha de factura',
        paidWord: 'pagados',
        paidTotalWord: 'Pagado',
        invoicesTitle: 'Listado de facturas de compra',
        paymentsTitle: 'Listado de pagos de facturas de compra',
        filePrefix: 'compras',
        invoicesApi: getPurchaseInvoicesReport,
        paymentsApi: getPurchasePaymentsReport,
        invoiceColumns: PURCHASE_INVOICE_COLUMNS,
        paymentColumns: PURCHASE_PAYMENT_COLUMNS,
    },
};

// Los filtros se recuerdan mientras dure la pestaña: así, al abrir una factura desde el listado y volver atrás,
// el listado sigue como estaba.
const FILTERS_KEY = 'reportFilters';

const readSavedFilters = () => {
    try {
        return JSON.parse(sessionStorage.getItem(FILTERS_KEY));
    } catch {
        return null;
    }
};

export default function ReportsPage() {
    const [searchParams, setSearchParams] = useSearchParams();
    const type = searchParams.get('type') === 'purchase' ? 'purchase' : 'sales';
    const tab = searchParams.get('tab') === 'payments' ? 'payments' : 'invoices';
    const config = CONFIG[type];

    const currentYear = new Date().getFullYear();
    const [initialFrom, initialTo] = periodRange(currentYear, 'year');

    // Si se llega desde una factura (enlace "Listado y exportación de pagos"), viene filtrada por ella y sin
    // límite de fechas, para que estas no la oculten.
    const arrivedFromInvoice = Boolean(searchParams.get('invoiceId'));

    const [saved] = useState(() => (arrivedFromInvoice ? null : readSavedFilters()));
    // El cliente/proveedor y la factura elegidos solo valen si son del mismo tipo (ventas o compras).
    const savedSameType = saved?.type === type;

    const [year, setYear] = useState(saved?.year ?? String(currentYear));
    const [from, setFrom] = useState(arrivedFromInvoice ? '' : (saved?.from ?? initialFrom));
    const [to, setTo] = useState(arrivedFromInvoice ? '' : (saved?.to ?? initialTo));
    const [partyId, setPartyId] = useState(savedSameType ? saved.partyId : '');
    const [invoiceId, setInvoiceId] = useState(searchParams.get('invoiceId') ?? (savedSameType ? saved.invoiceId : ''));
    const [paid, setPaid] = useState(saved?.paid ?? '');
    const [exporting, setExporting] = useState(false);
    const [exportError, setExportError] = useState(null);
    // El último archivo generado: { url, fileName, key }, para ofrecer un enlace por si la descarga no saltó sola.
    const [exported, setExported] = useState(null);
    const [result, setResult] = useState({ key: null, data: null, error: null });

    const customers = useCustomerStore((state) => state.customers);
    const fetchCustomers = useCustomerStore((state) => state.fetchCustomers);
    const suppliers = useSupplierStore((state) => state.suppliers);
    const fetchSuppliers = useSupplierStore((state) => state.fetchSuppliers);
    const salesInvoices = useSalesInvoiceStore((state) => state.salesInvoices);
    const fetchSalesInvoices = useSalesInvoiceStore((state) => state.fetchSalesInvoices);
    const purchaseInvoices = usePurchaseInvoiceStore((state) => state.purchaseInvoices);
    const fetchPurchaseInvoices = usePurchaseInvoiceStore((state) => state.fetchPurchaseInvoices);

    useEffect(() => {
        if (type === 'sales') {
            fetchCustomers();
            fetchSalesInvoices();
        } else {
            fetchSuppliers();
            fetchPurchaseInvoices();
        }
    }, [type, fetchCustomers, fetchSalesInvoices, fetchSuppliers, fetchPurchaseInvoices]);

    useEffect(() => {
        try {
            sessionStorage.setItem(FILTERS_KEY, JSON.stringify({ type, year, from, to, partyId, invoiceId, paid }));
        } catch {
            // Sin almacenamiento disponible: los filtros no se recuerdan.
        }
    }, [type, year, from, to, partyId, invoiceId, paid]);

    // Libera el archivo anterior al generar otro o al salir de la pantalla.
    useEffect(() => {
        if (!exported) return undefined;

        return () => URL.revokeObjectURL(exported.url);
    }, [exported]);

    const query = useMemo(
        () => tab === 'invoices'
            ? { from, to, [config.partyParam]: partyId }
            : { from, to, [config.partyParam]: partyId, invoiceId, paid },
        [tab, config.partyParam, from, to, partyId, invoiceId, paid]
    );
    const queryKey = JSON.stringify([type, tab, query]);

    useEffect(() => {
        let cancelled = false;
        const request = tab === 'invoices' ? config.invoicesApi(query) : config.paymentsApi(query);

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
    }, [tab, config, query, queryKey]);

    const loading = result.key !== queryKey;
    const data = loading ? null : result.data;
    const rows = data?.rows ?? [];
    const columns = tab === 'invoices' ? config.invoiceColumns : config.paymentColumns;

    const partyOptions = type === 'sales'
        ? customers.map((customer) => ({
            value: customer.id,
            label: `${[customer.name, customer.surname].filter(Boolean).join(' ')} (${customer.dniCif})`,
            searchText: [customer.name, customer.surname, customer.dniCif].filter(Boolean).join(' '),
        }))
        : suppliers.map((supplier) => ({
            value: supplier.id,
            label: `${supplier.name} (${supplier.cif})`,
            searchText: [supplier.name, supplier.cif].filter(Boolean).join(' '),
        }));

    // Una factura de venta sin número es un borrador y no sale en los listados.
    const invoiceOptions = type === 'sales'
        ? salesInvoices
            .filter((invoice) => invoice.number)
            .map((invoice) => ({
                value: invoice.id,
                label: invoice.number,
                detail: [invoice.customerName, invoice.customerSurname].filter(Boolean).join(' '),
                searchText: `${invoice.number} ${invoice.customerName ?? ''} ${invoice.customerSurname ?? ''}`,
            }))
        : purchaseInvoices.map((invoice) => ({
            value: invoice.id,
            label: `${invoice.number} · ${invoice.supplierName}`,
            searchText: `${invoice.number} ${invoice.supplierName ?? ''}`,
        }));

    // Cambiar entre ventas y compras empieza de cero los filtros que no se pueden compartir.
    const changeType = (newType) => {
        if (newType === type) return;

        setPartyId('');
        setInvoiceId('');
        setSearchParams({ type: newType, tab });
    };

    const applyPeriod = (period) => {
        const [start, end] = periodRange(year, period);

        setFrom(start);
        setTo(end);
    };

    // Texto que describe los filtros aplicados; sale en la cabecera del Excel y del PDF.
    const describeFilters = () => {
        const parts = [];

        if (from || to) {
            parts.push(`${config.dateDescription} ${from ? `desde ${formatDate(from)}` : ''}${from && to ? ' ' : ''}${to ? `hasta ${formatDate(to)}` : ''}`);
        }
        if (partyId) {
            parts.push(`${config.party}: ${partyOptions.find((option) => String(option.value) === partyId)?.label ?? ''}`);
        }
        if (tab === 'payments' && invoiceId) {
            parts.push(`Factura: ${invoiceOptions.find((option) => String(option.value) === invoiceId)?.label ?? ''}`);
        }
        if (tab === 'payments' && paid) {
            parts.push(paid === 'true' ? `Solo ${config.paidWord}` : 'Solo pendientes');
        }

        return parts.length > 0 ? parts.join(' · ') : 'Sin filtros';
    };

    const exportOptions = () => {
        const isInvoices = tab === 'invoices';
        let subtitle = describeFilters();

        if (!isInvoices) {
            subtitle += ` · ${config.paidTotalWord}: ${formatCurrency(data.totalPaid)} · Pendiente: ${formatCurrency(data.totalPending)}`;
        }

        return {
            fileName: `${config.filePrefix}-${isInvoices ? 'facturas' : 'pagos'}-${from || 'inicio'}_${to || 'hoy'}`,
            sheetName: isInvoices ? 'Facturas' : 'Pagos',
            title: isInvoices ? config.invoicesTitle : config.paymentsTitle,
            subtitle,
            columns,
            rows,
            totals: isInvoices ? invoiceTotals : null,
            vatBreakdown: isInvoices ? vatRows : null,
        };
    };

    const handleExport = async (format) => {
        setExportError(null);
        setExported(null);
        setExporting(true);

        try {
            const exportFile = format === 'excel' ? exportExcel : exportPdf;
            const file = await exportFile(exportOptions());

            setExported({ ...file, key: queryKey });
        } catch (err) {
            console.error(err);
            // Se enseña la causa: sin ella no hay forma de saber qué ha fallado.
            setExportError(`No se ha podido generar el archivo: ${err.message}. Recarga la página (F5) y vuelve a intentarlo.`);
        } finally {
            setExporting(false);
        }
    };

    // Totales del listado de facturas, por clave de columna. La fila de totales se pinta sola a partir de ellos.
    const invoiceTotals = data && tab === 'invoices'
        ? {
            subtotal: data.totalSubtotal,
            ivaAmount: data.totalIva,
            total: data.total,
            paidAmount: data.totalPaid,
            pendingAmount: data.totalPending,
        }
        : null;
    const firstMoneyColumn = columns.findIndex((column) => column.type === 'money');

    // Desglose de IVA por tipo (solo en el listado de facturas), con su porcentaje en el nombre.
    const vatRows = (data && tab === 'invoices' ? data.vatBreakdown : []).map((item) => ({
        label: IVA_TYPE_LABELS[item.ivaType] ?? item.ivaType,
        base: item.base,
        vat: item.vat,
    }));

    return (
        <section className="space-y-6">
            <div className="flex flex-wrap items-center justify-between gap-4">
                <h2 className="text-2xl font-semibold">Listados</h2>

                <div className="inline-flex rounded-md border border-slate-300 bg-white p-0.5" role="group" aria-label="Tipo de listado">
                    {Object.entries(CONFIG).map(([key, item]) => (
                        <button
                            key={key}
                            type="button"
                            onClick={() => changeType(key)}
                            aria-pressed={type === key}
                            className={`rounded px-4 py-1.5 text-sm font-medium ${
                                type === key ? 'bg-blue-600 text-white' : 'text-slate-600 hover:bg-slate-100'
                            }`}
                        >
                            {item.label}
                        </button>
                    ))}
                </div>
            </div>

            <div className="flex gap-2 border-b border-slate-200">
                {TABS.map((item) => (
                    <button
                        key={item.id}
                        type="button"
                        onClick={() => setSearchParams({ type, tab: item.id })}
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
                            {config.dateWord} desde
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
                            {config.dateWord} hasta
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
                        <label htmlFor="reportParty" className="block text-xs font-medium text-slate-600">
                            {config.party}
                        </label>
                        <SearchSelect
                            id="reportParty"
                            options={partyOptions}
                            value={partyId}
                            onChange={setPartyId}
                            placeholder={config.allParties}
                        />
                        {partyId && (
                            <button
                                type="button"
                                onClick={() => setPartyId('')}
                                className="mt-1 text-xs font-medium text-blue-600 hover:underline"
                            >
                                Quitar {config.party.toLowerCase()}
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
                                    <option value="">{`${config.paidTotalWord} y pendientes`}</option>
                                    <option value="true">{`Solo ${config.paidWord}`}</option>
                                    <option value="false">Solo pendientes</option>
                                </select>
                            </div>
                        </>
                    )}
                </div>
            </div>

            {result.error && !loading && <p role="alert" className={alertClass}>{result.error}</p>}
            {exportError && <p role="alert" className={alertClass}>{exportError}</p>}
            {exported && exported.key === queryKey && (
                <p role="status" className="rounded-lg border border-green-200 bg-green-50 px-4 py-3 text-sm text-green-700">
                    Archivo generado: busca <strong>{exported.fileName}</strong> en tus descargas. Si no se ha descargado,{' '}
                    <a href={exported.url} download={exported.fileName} className="font-semibold underline">
                        pulsa aquí
                    </a>
                    .
                </p>
            )}
            {loading && <p className="text-slate-500">Cargando...</p>}

            {data && (
                <>
                    <div className="flex flex-wrap items-center gap-3">
                        <p className="text-sm text-slate-600">
                            {rows.length} {rows.length === 1 ? 'fila' : 'filas'}
                            {rows.length > 0 && ' · haz clic en una para abrir la factura'}
                            {tab === 'payments' && (
                                <>
                                    {' · '}{config.paidTotalWord}: <span className="font-medium text-green-700">{formatCurrency(data.totalPaid)}</span>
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
                                        <ClickableRow
                                            key={row.paymentId ?? row.id}
                                            to={`/${type}-invoices/${row.invoiceId ?? row.id}`}
                                        >
                                            {columns.map((column) => (
                                                <td
                                                    key={column.key}
                                                    className={`px-4 py-2 text-slate-700 ${column.type === 'money' ? 'text-right' : ''}`}
                                                >
                                                    {textValue(column, row) || <span className="text-slate-300">—</span>}
                                                </td>
                                            ))}
                                        </ClickableRow>
                                    ))}
                                </tbody>
                                {invoiceTotals && (
                                    <tfoot className="bg-slate-50 font-semibold text-slate-900">
                                        <tr>
                                            <td className="px-4 py-3" colSpan={firstMoneyColumn}>TOTAL</td>
                                            {columns.slice(firstMoneyColumn).map((column) => (
                                                <td key={column.key} className="px-4 py-3 text-right">
                                                    {invoiceTotals[column.key] != null && formatCurrency(invoiceTotals[column.key])}
                                                </td>
                                            ))}
                                        </tr>
                                    </tfoot>
                                )}
                            </table>
                        </div>
                    )}

                    {tab === 'invoices' && vatRows.length > 0 && (
                        <div className={cardClass}>
                            <h3 className="mb-3 text-base font-semibold">
                                {type === 'sales' ? 'Desglose de IVA repercutido' : 'Desglose de IVA soportado'}
                            </h3>
                            <table className="min-w-full max-w-xl divide-y divide-slate-200 text-sm">
                                <thead className="text-left text-xs font-semibold uppercase tracking-wide text-slate-500">
                                    <tr>
                                        <th className="py-2 pr-4">Tipo de IVA</th>
                                        <th className="py-2 pr-4 text-right">Base imponible</th>
                                        <th className="py-2 text-right">Cuota</th>
                                    </tr>
                                </thead>
                                <tbody className="divide-y divide-slate-100">
                                    {vatRows.map((item) => (
                                        <tr key={item.label}>
                                            <td className="py-2 pr-4 text-slate-700">{item.label}</td>
                                            <td className="py-2 pr-4 text-right text-slate-900">{formatCurrency(item.base)}</td>
                                            <td className="py-2 text-right text-slate-900">{formatCurrency(item.vat)}</td>
                                        </tr>
                                    ))}
                                </tbody>
                            </table>
                        </div>
                    )}
                </>
            )}
        </section>
    );
}
