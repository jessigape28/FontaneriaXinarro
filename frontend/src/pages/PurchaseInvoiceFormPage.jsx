import { useEffect, useState } from "react";
import { Link, useNavigate, useParams } from "react-router-dom";
import { getPurchaseInvoice } from "../api/purchaseInvoices";
import { useItemStore } from "../store/itemStore";
import { usePurchaseInvoiceStore } from "../store/purchaseInvoiceStore";
import { useSupplierStore } from "../store/supplierStore";
import Field from "../components/Field";
import SearchSelect from "../components/SearchSelect";
import { alertClass, buttonPrimary, buttonSecondary, cardClass, inputClass } from "../components/uiClasses";
import { IVA_RATES, IVA_TYPE_LABELS, PAYMENT_TERMS } from "../constants/enums";
import { addDays, formatCurrency, todayISO } from "../utils/format";
import { toNull } from "../utils/text";

const DEFAULT_IVA = 'GENERAL_21';
const DEFAULT_TERM = 'NET_30';

const TERM_DAYS = { CASH: 0, NET_15: 15, NET_30: 30, NET_60: 60 };

const emptyLine = () => ({
    itemId: '',
    description: '',
    quantity: '1',
    unitPrice: '',
    ivaType: DEFAULT_IVA,
});

// Importes de una línea en céntimos (números enteros), para evitar los errores de redondeo
// de los decimales en coma flotante. Es solo una vista previa: el servidor recalcula todo.
// A diferencia de una venta, el artículo es opcional: sin él, el precio es el que escribas.
const calculateLine = (line, items) => {
    const item = items.find((candidate) => String(candidate.id) === line.itemId);
    const price = line.unitPrice !== '' ? Number(line.unitPrice) : (item?.price ?? 0);
    const quantity = Number(line.quantity) || 0;

    const subtotalCents = Math.round(price * 100) * quantity;
    const ivaCents = Math.round((subtotalCents * (IVA_RATES[line.ivaType] ?? 0)) / 100);

    return { subtotalCents, ivaCents };
};

const toCents = (value) => Math.round(Number(value || 0) * 100);

export default function PurchaseInvoiceFormPage() {
    const navigate = useNavigate();
    const { id } = useParams();
    const isEditing = Boolean(id);

    const suppliers = useSupplierStore((state) => state.suppliers);
    const suppliersLoading = useSupplierStore((state) => state.loading);
    const fetchSuppliers = useSupplierStore((state) => state.fetchSuppliers);

    const items = useItemStore((state) => state.items);
    const itemsLoading = useItemStore((state) => state.loading);
    const fetchItems = useItemStore((state) => state.fetchItems);

    const addPurchaseInvoice = usePurchaseInvoiceStore((state) => state.addPurchaseInvoice);
    const editPurchaseInvoice = usePurchaseInvoiceStore((state) => state.editPurchaseInvoice);

    const [supplierId, setSupplierId] = useState('');
    const [number, setNumber] = useState('');
    const [issueDate, setIssueDate] = useState(todayISO());
    const [paymentTerm, setPaymentTerm] = useState(DEFAULT_TERM);
    const [notes, setNotes] = useState('');
    const [lines, setLines] = useState([emptyLine()]);
    // Vencimientos a mano, para proveedores que dividen el pago. Si no, uno solo según el plazo.
    const [splitPayments, setSplitPayments] = useState(false);
    const [installments, setInstallments] = useState([]);
    const [error, setError] = useState(null);
    const [loadError, setLoadError] = useState(null);
    const [loadingInvoice, setLoadingInvoice] = useState(isEditing);
    const [saving, setSaving] = useState(false);

    useEffect(() => {
        fetchSuppliers();
        fetchItems();
    }, [fetchSuppliers, fetchItems]);

    // En modo edición, carga la factura y rellena el formulario con sus datos.
    useEffect(() => {
        if (!isEditing) return;

        getPurchaseInvoice(id)
            .then((invoice) => {
                if (invoice.payments.some((payment) => payment.paid)) {
                    setLoadError('Esta factura tiene pagos registrados. Deshazlos antes de editarla.');
                    return;
                }

                setSupplierId(String(invoice.supplierId));
                setNumber(invoice.number ?? '');
                setIssueDate(invoice.issueDate ?? todayISO());
                setPaymentTerm(invoice.paymentTerm ?? DEFAULT_TERM);
                setNotes(invoice.notes ?? '');
                setLines(invoice.lines.map((line) => ({
                    itemId: line.idItem != null ? String(line.idItem) : '',
                    description: line.description ?? '',
                    quantity: String(line.quantity),
                    unitPrice: String(line.unitPrice),
                    ivaType: line.ivaType,
                })));

                // Un único vencimiento a la fecha que marca el plazo se regenera solo; si no, se conserva a mano.
                const expectedDue = addDays(invoice.issueDate, TERM_DAYS[invoice.paymentTerm] ?? 0);
                const custom = invoice.payments.length > 1
                    || (invoice.payments.length === 1 && invoice.payments[0].dueDate !== expectedDue);

                setSplitPayments(custom);
                setInstallments(custom
                    ? invoice.payments.map((payment) => ({
                        dueDate: payment.dueDate,
                        amount: String(payment.amount),
                    }))
                    : []);
            })
            .catch((err) => {
                console.error(err);
                setLoadError(
                    err.response?.status === 404
                        ? 'La factura no existe'
                        : 'No se ha podido cargar la factura'
                );
            })
            .finally(() => setLoadingInvoice(false));
    }, [id, isEditing]);

    const updateLine = (index, name, value) => {
        setLines((prev) =>
            prev.map((line, i) => {
                if (i !== index) return line;
                if (name !== 'itemId') return { ...line, [name]: value };

                // Al cambiar de artículo, el precio y la descripción dejan de ser los del anterior,
                // salvo que la descripción sea una que escribiste tú a mano.
                const previousItem = items.find((item) => String(item.id) === line.itemId);
                const hasCustomDescription =
                    line.description !== '' && line.description !== previousItem?.name;

                return {
                    ...line,
                    itemId: value,
                    unitPrice: '',
                    description: hasCustomDescription ? line.description : '',
                };
            })
        );
    };

    const handleLineChange = (index, event) => {
        updateLine(index, event.target.name, event.target.value);
    };

    const lineTotals = lines.map((line) => calculateLine(line, items));
    const subtotalCents = lineTotals.reduce((sum, line) => sum + line.subtotalCents, 0);
    const ivaCents = lineTotals.reduce((sum, line) => sum + line.ivaCents, 0);
    const totalCents = subtotalCents + ivaCents;

    const installmentsCents = installments.reduce((sum, row) => sum + toCents(row.amount), 0);

    // Al activar la división, se proponen dos vencimientos: la mitad a la fecha del plazo y el resto 30 días después.
    const handleSplitChange = (checked) => {
        setSplitPayments(checked);
        if (!checked) return;

        const firstDue = addDays(issueDate, TERM_DAYS[paymentTerm] ?? 0);
        const half = Math.floor(totalCents / 2);

        setInstallments([
            { dueDate: firstDue, amount: (half / 100).toFixed(2) },
            { dueDate: addDays(firstDue, 30), amount: ((totalCents - half) / 100).toFixed(2) },
        ]);
    };

    const updateInstallment = (index, name, value) => {
        setInstallments((prev) => prev.map((row, i) => (i === index ? { ...row, [name]: value } : row)));
    };

    const supplierOptions = suppliers.map((supplier) => ({
        value: supplier.id,
        label: `${supplier.name} (${supplier.cif})`,
        searchText: [supplier.name, supplier.cif].filter(Boolean).join(' '),
    }));

    const itemOptions = items.map((item) => ({
        value: item.id,
        label: `${item.name} · ${formatCurrency(item.price)}`,
        detail: [item.brand, item.model].filter(Boolean).join(' '),
        searchText: [item.name, item.brand, item.model].filter(Boolean).join(' '),
    }));

    const handleSubmit = async (event) => {
        event.preventDefault();
        setError(null);

        if (!supplierId) {
            setError('Selecciona un proveedor');
            return;
        }

        if (!number.trim()) {
            setError('Indica el número de la factura del proveedor');
            return;
        }

        if (lines.length === 0) {
            setError('Añade al menos una línea a la factura');
            return;
        }

        for (let index = 0; index < lines.length; index++) {
            const line = lines[index];

            if (!line.itemId && !line.description.trim()) {
                setError(`La línea ${index + 1} necesita un artículo o una descripción`);
                return;
            }

            if (!line.itemId && line.unitPrice === '') {
                setError(`La línea ${index + 1} no tiene artículo: indica su precio`);
                return;
            }
        }

        if (splitPayments) {
            if (installments.length === 0) {
                setError('Añade al menos un vencimiento');
                return;
            }

            if (installments.some((row) => !row.dueDate || !(toCents(row.amount) > 0))) {
                setError('Cada vencimiento necesita una fecha y un importe mayor que cero');
                return;
            }

            if (installmentsCents !== totalCents) {
                setError(
                    `Los vencimientos suman ${formatCurrency(installmentsCents / 100)} y el total de la factura es ` +
                    formatCurrency(totalCents / 100)
                );
                return;
            }
        }

        setSaving(true);

        const payload = {
            supplierId: Number(supplierId),
            number: number.trim(),
            issueDate,
            paymentTerm,
            notes: toNull(notes),
            lines: lines.map((line) => ({
                itemId: line.itemId ? Number(line.itemId) : null,
                description: toNull(line.description),
                quantity: Number(line.quantity),
                unitPrice: line.unitPrice === '' ? null : Number(line.unitPrice),
                ivaType: line.ivaType,
            })),
            payments: splitPayments
                ? installments.map((row) => ({ dueDate: row.dueDate, amount: Number(row.amount) }))
                : null,
        };

        try {
            const saved = isEditing
                ? await editPurchaseInvoice(id, payload)
                : await addPurchaseInvoice(payload);
            navigate(`/purchase-invoices/${saved.id}`);
        } catch (err) {
            setError(err.response?.data?.message ?? 'No se ha podido guardar la factura');
        } finally {
            setSaving(false);
        }
    };

    if (suppliersLoading || itemsLoading || loadingInvoice) {
        return <p className="text-slate-500">Cargando...</p>;
    }

    if (loadError) {
        return (
            <div className="mx-auto max-w-4xl space-y-4">
                <p role="alert" className={alertClass}>{loadError}</p>
                <Link to="/purchase-invoices" className="text-sm font-medium text-blue-600 hover:underline">
                    ← Volver a las facturas de compra
                </Link>
            </div>
        );
    }

    return (
        <form onSubmit={handleSubmit} className="mx-auto max-w-4xl space-y-6">
            <div>
                <h2 className="text-2xl font-semibold">
                    {isEditing ? 'Editar factura de compra' : 'Nueva factura de compra'}
                </h2>
                <p className="mt-1 text-sm text-slate-500">
                    El número y la fecha son los que figuran en la factura del proveedor.
                </p>
            </div>

            <section className={cardClass}>
                <h3 className="mb-4 text-base font-semibold">Datos de la factura</h3>
                <div className="grid gap-4 sm:grid-cols-2">
                    <Field label="Proveedor" htmlFor="supplierId" className="sm:col-span-2">
                        <SearchSelect
                            id="supplierId"
                            options={supplierOptions}
                            value={supplierId}
                            onChange={setSupplierId}
                            placeholder="Busca por nombre o CIF"
                            emptyText="Ningún proveedor coincide"
                        />
                    </Field>

                    <Field label="Número de factura del proveedor" htmlFor="number">
                        <input
                            id="number"
                            value={number}
                            onChange={(e) => setNumber(e.target.value)}
                            maxLength={60}
                            className={inputClass}
                        />
                    </Field>

                    <Field label="Fecha de la factura" htmlFor="issueDate">
                        <input
                            id="issueDate"
                            type="date"
                            max={todayISO()}
                            value={issueDate}
                            onChange={(e) => setIssueDate(e.target.value)}
                            required
                            className={inputClass}
                        />
                    </Field>

                    <Field label="Plazo de pago" htmlFor="paymentTerm">
                        <select
                            id="paymentTerm"
                            value={paymentTerm}
                            onChange={(e) => setPaymentTerm(e.target.value)}
                            className={inputClass}
                        >
                            {PAYMENT_TERMS.map((term) => (
                                <option key={term.value} value={term.value}>{term.label}</option>
                            ))}
                        </select>
                    </Field>

                    <Field label="Notas" htmlFor="notes">
                        <input
                            id="notes"
                            value={notes}
                            onChange={(e) => setNotes(e.target.value)}
                            className={inputClass}
                        />
                    </Field>
                </div>
            </section>

            <section className={cardClass}>
                <div className="mb-4 flex items-center justify-between">
                    <h3 className="text-base font-semibold">Líneas</h3>
                    <button type="button" onClick={() => setLines((prev) => [...prev, emptyLine()])} className={buttonSecondary}>
                        + Añadir línea
                    </button>
                </div>

                {lines.length === 0 && (
                    <p className="text-sm text-slate-500">La factura no tiene líneas.</p>
                )}

                <div className="space-y-4">
                    {lines.map((line, index) => (
                        <div key={index} className="rounded-md border border-slate-200 bg-slate-50 p-4">
                            <div className="grid gap-3 sm:grid-cols-12">
                                <Field label="Artículo (opcional)" htmlFor={`itemId-${index}`} className="sm:col-span-5">
                                    <SearchSelect
                                        id={`itemId-${index}`}
                                        options={itemOptions}
                                        value={line.itemId}
                                        onChange={(value) => updateLine(index, 'itemId', value)}
                                        placeholder="Sin artículo: escribe la descripción"
                                        emptyText="Ningún artículo coincide"
                                    />
                                </Field>

                                <Field label="Cantidad" htmlFor={`quantity-${index}`} className="sm:col-span-2">
                                    <input
                                        id={`quantity-${index}`}
                                        name="quantity"
                                        type="number"
                                        min="1"
                                        step="1"
                                        value={line.quantity}
                                        onChange={(e) => handleLineChange(index, e)}
                                        required
                                        className={inputClass}
                                    />
                                </Field>

                                <Field
                                    label={line.itemId ? 'Precio (opcional)' : 'Precio'}
                                    htmlFor={`unitPrice-${index}`}
                                    className="sm:col-span-2"
                                >
                                    <input
                                        id={`unitPrice-${index}`}
                                        name="unitPrice"
                                        type="number"
                                        min="0"
                                        step="0.01"
                                        placeholder={line.itemId ? 'Catálogo' : ''}
                                        value={line.unitPrice}
                                        onChange={(e) => handleLineChange(index, e)}
                                        className={inputClass}
                                    />
                                </Field>

                                <Field label="IVA" htmlFor={`ivaType-${index}`} className="sm:col-span-3">
                                    <select
                                        id={`ivaType-${index}`}
                                        name="ivaType"
                                        value={line.ivaType}
                                        onChange={(e) => handleLineChange(index, e)}
                                        className={inputClass}
                                    >
                                        {Object.entries(IVA_TYPE_LABELS).map(([value, label]) => (
                                            <option key={value} value={value}>{label}</option>
                                        ))}
                                    </select>
                                </Field>

                                <Field
                                    label={line.itemId ? 'Descripción (opcional, por defecto el nombre del artículo)' : 'Descripción'}
                                    htmlFor={`description-${index}`}
                                    className="sm:col-span-9"
                                >
                                    <input
                                        id={`description-${index}`}
                                        name="description"
                                        value={line.description}
                                        onChange={(e) => handleLineChange(index, e)}
                                        className={inputClass}
                                    />
                                </Field>

                                <div className="flex items-end justify-between sm:col-span-3 sm:flex-col sm:items-end">
                                    <span className="text-sm font-semibold text-slate-900">
                                        {formatCurrency(lineTotals[index].subtotalCents / 100)}
                                    </span>
                                    <button
                                        type="button"
                                        onClick={() => setLines((prev) => prev.filter((_, i) => i !== index))}
                                        className="text-sm font-medium text-red-600 hover:underline"
                                    >
                                        Quitar línea
                                    </button>
                                </div>
                            </div>
                        </div>
                    ))}
                </div>

                <div className="ml-auto mt-6 w-full max-w-xs space-y-2 text-sm">
                    <div className="flex justify-between text-slate-600">
                        <span>Base imponible</span>
                        <span>{formatCurrency(subtotalCents / 100)}</span>
                    </div>
                    <div className="flex justify-between text-slate-600">
                        <span>IVA</span>
                        <span>{formatCurrency(ivaCents / 100)}</span>
                    </div>
                    <div className="flex justify-between border-t border-slate-200 pt-2 text-base font-semibold text-slate-900">
                        <span>Total</span>
                        <span>{formatCurrency(totalCents / 100)}</span>
                    </div>
                    <p className="text-xs text-slate-400">
                        Vista previa: el importe definitivo lo calcula el servidor al guardar.
                    </p>
                </div>
            </section>

            <section className={cardClass}>
                <h3 className="mb-1 text-base font-semibold">Vencimientos</h3>

                <label className="flex items-center gap-2 text-sm text-slate-700">
                    <input
                        type="checkbox"
                        checked={splitPayments}
                        onChange={(e) => handleSplitChange(e.target.checked)}
                    />
                    Este proveedor divide el pago en varios vencimientos
                </label>

                {!splitPayments ? (
                    <p className="mt-2 text-sm text-slate-500">
                        Se creará un único vencimiento por el total, a {TERM_DAYS[paymentTerm] ?? 0} días de la fecha de
                        la factura.
                    </p>
                ) : (
                    <div className="mt-4 space-y-3">
                        {installments.map((row, index) => (
                            <div key={index} className="flex flex-wrap items-end gap-3">
                                <Field label="Vencimiento" htmlFor={`dueDate-${index}`}>
                                    <input
                                        id={`dueDate-${index}`}
                                        type="date"
                                        min={issueDate}
                                        value={row.dueDate}
                                        onChange={(e) => updateInstallment(index, 'dueDate', e.target.value)}
                                        className={inputClass}
                                    />
                                </Field>
                                <Field label="Importe (€)" htmlFor={`amount-${index}`}>
                                    <input
                                        id={`amount-${index}`}
                                        type="number"
                                        min="0.01"
                                        step="0.01"
                                        value={row.amount}
                                        onChange={(e) => updateInstallment(index, 'amount', e.target.value)}
                                        className={inputClass}
                                    />
                                </Field>
                                <button
                                    type="button"
                                    onClick={() => setInstallments((prev) => prev.filter((_, i) => i !== index))}
                                    className="pb-2 text-sm font-medium text-red-600 hover:underline"
                                >
                                    Quitar
                                </button>
                            </div>
                        ))}

                        <div className="flex flex-wrap items-center gap-4">
                            <button
                                type="button"
                                onClick={() => setInstallments((prev) => [
                                    ...prev,
                                    { dueDate: addDays(issueDate, TERM_DAYS[paymentTerm] ?? 0), amount: '' },
                                ])}
                                className={buttonSecondary}
                            >
                                + Añadir vencimiento
                            </button>
                            <p className={`text-sm ${installmentsCents === totalCents ? 'text-green-700' : 'font-medium text-red-600'}`}>
                                Suman {formatCurrency(installmentsCents / 100)} de {formatCurrency(totalCents / 100)}
                            </p>
                        </div>
                    </div>
                )}
            </section>

            {error && <p role="alert" className={alertClass}>{error}</p>}

            <div className="flex justify-end gap-3">
                <Link to="/purchase-invoices" className={buttonSecondary}>Cancelar</Link>
                <button type="submit" disabled={saving} className={buttonPrimary}>
                    {saving ? 'Guardando...' : isEditing ? 'Guardar cambios' : 'Guardar factura'}
                </button>
            </div>
        </form>
    );
}
