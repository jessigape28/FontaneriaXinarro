import { useEffect, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { useCustomerStore } from "../store/customerStore";
import { useItemStore } from "../store/itemStore";
import { useSalesInvoiceStore } from "../store/salesInvoiceStore";
import Field from "../components/Field";
import SearchSelect from "../components/SearchSelect";
import { alertClass, buttonPrimary, buttonSecondary, cardClass, inputClass } from "../components/uiClasses";
import { IVA_RATES, IVA_TYPE_LABELS, PAYMENT_TERMS } from "../constants/enums";
import { formatCurrency } from "../utils/format";
import { toNull } from "../utils/text";

const DEFAULT_IVA = 'GENERAL_21';

const emptyLine = (ivaType) => ({
    itemId: '',
    description: '',
    quantity: '1',
    unitPrice: '',
    ivaType,
});

// Importes de una línea en céntimos (números enteros), para evitar los errores de redondeo
// de los decimales en coma flotante. Es solo una vista previa: el servidor recalcula todo.
const calculateLine = (line, items) => {
    const item = items.find((candidate) => String(candidate.id) === line.itemId);
    const price = line.unitPrice !== '' ? Number(line.unitPrice) : (item?.price ?? 0);
    const quantity = Number(line.quantity) || 0;

    const subtotalCents = Math.round(price * 100) * quantity;
    const ivaCents = Math.round((subtotalCents * (IVA_RATES[line.ivaType] ?? 0)) / 100);

    return { subtotalCents, ivaCents };
};

export default function SalesInvoiceFormPage() {
    const navigate = useNavigate();

    const customers = useCustomerStore((state) => state.customers);
    const customersLoading = useCustomerStore((state) => state.loading);
    const fetchCustomers = useCustomerStore((state) => state.fetchCustomers);

    const items = useItemStore((state) => state.items);
    const itemsLoading = useItemStore((state) => state.loading);
    const fetchItems = useItemStore((state) => state.fetchItems);

    const addSalesInvoice = useSalesInvoiceStore((state) => state.addSalesInvoice);

    const [customerId, setCustomerId] = useState('');
    const [paymentTerm, setPaymentTerm] = useState('CASH');
    const [notes, setNotes] = useState('');
    const [lines, setLines] = useState([emptyLine(DEFAULT_IVA)]);
    const [error, setError] = useState(null);
    const [saving, setSaving] = useState(false);

    useEffect(() => {
        fetchCustomers();
        fetchItems();
    }, [fetchCustomers, fetchItems]);

    // Al elegir cliente, todas las líneas pasan al IVA de ese cliente (se puede cambiar línea a línea).
    const handleCustomerChange = (newCustomerId) => {
        setCustomerId(newCustomerId);

        const customer = customers.find((candidate) => String(candidate.id) === newCustomerId);
        if (customer) {
            setLines((prev) => prev.map((line) => ({ ...line, ivaType: customer.ivaType })));
        }
    };

    const updateLine = (index, name, value) => {
        setLines((prev) =>
            prev.map((line, i) => (i === index ? { ...line, [name]: value } : line))
        );
    };

    const handleLineChange = (index, event) => {
        updateLine(index, event.target.name, event.target.value);
    };

    const addLine = () => {
        const customer = customers.find((candidate) => String(candidate.id) === customerId);
        setLines((prev) => [...prev, emptyLine(customer?.ivaType ?? DEFAULT_IVA)]);
    };

    const removeLine = (index) => {
        setLines((prev) => prev.filter((_, i) => i !== index));
    };

    const lineTotals = lines.map((line) => calculateLine(line, items));
    const subtotalCents = lineTotals.reduce((sum, line) => sum + line.subtotalCents, 0);
    const ivaCents = lineTotals.reduce((sum, line) => sum + line.ivaCents, 0);

    // Opciones de los buscadores. searchText amplía por qué datos se puede buscar.
    const customerOptions = customers.map((customer) => ({
        value: customer.id,
        label: `${[customer.name, customer.surname].filter(Boolean).join(' ')} (${customer.dniCif})`,
        detail: customer.addresses.map((address) => `${address.street}, ${address.town}`).join(' · '),
        searchText: [
            customer.name,
            customer.surname,
            customer.dniCif,
            customer.phone,
            ...customer.addresses.flatMap((address) => [address.street, address.town, address.postalCode]),
        ].filter(Boolean).join(' '),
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

        // Los buscadores no son campos nativos, así que "required" no les sirve: se valida aquí.
        if (!customerId) {
            setError('Selecciona un cliente');
            return;
        }

        if (lines.length === 0) {
            setError('Añade al menos una línea a la factura');
            return;
        }

        const lineWithoutItem = lines.findIndex((line) => !line.itemId);
        if (lineWithoutItem !== -1) {
            setError(`Selecciona un artículo en la línea ${lineWithoutItem + 1}`);
            return;
        }

        setSaving(true);

        const payload = {
            customerId: Number(customerId),
            paymentTerm,
            notes: toNull(notes),
            invoiceLines: lines.map((line) => ({
                itemId: Number(line.itemId),
                description: toNull(line.description),
                quantity: Number(line.quantity),
                unitPrice: line.unitPrice === '' ? null : Number(line.unitPrice),
                ivaType: line.ivaType,
            })),
        };

        try {
            const created = await addSalesInvoice(payload);
            navigate(`/sales-invoices/${created.id}`);
        } catch (err) {
            setError(err.response?.data?.message ?? 'No se ha podido guardar la factura');
        } finally {
            setSaving(false);
        }
    };

    if (customersLoading || itemsLoading) return <p className="text-slate-500">Cargando...</p>;

    return (
        <form onSubmit={handleSubmit} className="mx-auto max-w-4xl space-y-6">
            <div>
                <h2 className="text-2xl font-semibold">Nueva factura de venta</h2>
                <p className="mt-1 text-sm text-slate-500">
                    Se guarda como borrador, sin número. Podrás revisarla antes de emitirla.
                </p>
            </div>

            <section className={cardClass}>
                <h3 className="mb-4 text-base font-semibold">Datos de la factura</h3>
                <div className="grid gap-4 sm:grid-cols-2">
                    <Field label="Cliente" htmlFor="customerId" className="sm:col-span-2">
                        <SearchSelect
                            id="customerId"
                            options={customerOptions}
                            value={customerId}
                            onChange={handleCustomerChange}
                            placeholder="Busca por nombre, DNI/CIF, teléfono o dirección"
                            emptyText="Ningún cliente coincide"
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
                    <button type="button" onClick={addLine} className={buttonSecondary}>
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
                                <Field label="Artículo" htmlFor={`itemId-${index}`} className="sm:col-span-5">
                                    <SearchSelect
                                        id={`itemId-${index}`}
                                        options={itemOptions}
                                        value={line.itemId}
                                        onChange={(value) => updateLine(index, 'itemId', value)}
                                        placeholder="Busca por nombre, marca o modelo"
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

                                <Field label="Precio (opcional)" htmlFor={`unitPrice-${index}`} className="sm:col-span-2">
                                    <input
                                        id={`unitPrice-${index}`}
                                        name="unitPrice"
                                        type="number"
                                        min="0"
                                        step="0.01"
                                        placeholder="Catálogo"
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
                                    label="Descripción (opcional, por defecto el nombre del artículo)"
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
                                        onClick={() => removeLine(index)}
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
                        <span>Subtotal</span>
                        <span>{formatCurrency(subtotalCents / 100)}</span>
                    </div>
                    <div className="flex justify-between text-slate-600">
                        <span>IVA</span>
                        <span>{formatCurrency(ivaCents / 100)}</span>
                    </div>
                    <div className="flex justify-between border-t border-slate-200 pt-2 text-base font-semibold text-slate-900">
                        <span>Total</span>
                        <span>{formatCurrency((subtotalCents + ivaCents) / 100)}</span>
                    </div>
                    <p className="text-xs text-slate-400">
                        Vista previa: el importe definitivo lo calcula el servidor al guardar.
                    </p>
                </div>
            </section>

            {error && <p role="alert" className={alertClass}>{error}</p>}

            <div className="flex justify-end gap-3">
                <Link to="/sales-invoices" className={buttonSecondary}>Cancelar</Link>
                <button type="submit" disabled={saving} className={buttonPrimary}>
                    {saving ? 'Guardando...' : 'Guardar borrador'}
                </button>
            </div>
        </form>
    );
}
