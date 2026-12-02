import { useEffect, useState } from "react";
import { Link, useNavigate, useParams } from "react-router-dom";
import { getSalesInvoice } from "../api/salesInvoices";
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

// Convierte la factura que devuelve el servidor al formato del formulario.
// El precio de cada línea se carga tal cual está guardado, para que editar no lo cambie.
const toForm = (invoice) => ({
    customerId: String(invoice.customerId),
    paymentTerm: invoice.paymentTerm ?? 'CASH',
    reference: invoice.reference ?? '',
    notes: invoice.notes ?? '',
    workDescription: invoice.workDescription ?? '',
    lines: invoice.lines.map((line) => ({
        itemId: line.idItem != null ? String(line.idItem) : '',
        description: line.description ?? '',
        quantity: String(line.quantity),
        unitPrice: String(line.unitPrice),
        ivaType: line.ivaType,
    })),
});

export default function SalesInvoiceFormPage() {
    const navigate = useNavigate();
    const { id } = useParams();
    const isEditing = Boolean(id);

    const customers = useCustomerStore((state) => state.customers);
    const customersLoading = useCustomerStore((state) => state.loading);
    const fetchCustomers = useCustomerStore((state) => state.fetchCustomers);

    const items = useItemStore((state) => state.items);
    const itemsLoading = useItemStore((state) => state.loading);
    const fetchItems = useItemStore((state) => state.fetchItems);

    const addSalesInvoice = useSalesInvoiceStore((state) => state.addSalesInvoice);
    const editSalesInvoice = useSalesInvoiceStore((state) => state.editSalesInvoice);

    const [customerId, setCustomerId] = useState('');
    const [paymentTerm, setPaymentTerm] = useState('CASH');
    const [reference, setReference] = useState('');
    const [notes, setNotes] = useState('');
    const [workDescription, setWorkDescription] = useState('');
    // Dirección del cliente que saldrá en la factura. Vacío = la que corresponda por defecto (ver addressOptions).
    const [billingAddressId, setBillingAddressId] = useState('');
    // Al editar: el destinatario que la factura ya tiene guardado.
    const [storedRecipient, setStoredRecipient] = useState(null);
    // Solo en modo edición de una factura ya emitida: su número y el motivo del cambio.
    const [isIssued, setIsIssued] = useState(false);
    const [invoiceNumber, setInvoiceNumber] = useState('');
    const [reason, setReason] = useState('');
    const [lines, setLines] = useState([emptyLine(DEFAULT_IVA)]);
    const [error, setError] = useState(null);
    const [loadError, setLoadError] = useState(null);
    const [loadingInvoice, setLoadingInvoice] = useState(isEditing);
    const [saving, setSaving] = useState(false);

    useEffect(() => {
        fetchCustomers();
        fetchItems();
    }, [fetchCustomers, fetchItems]);

    // En modo edición, carga el borrador y rellena el formulario con sus datos.
    useEffect(() => {
        if (!isEditing) return;

        getSalesInvoice(id)
            .then((invoice) => {
                if (invoice.status !== 'DRAFT' && invoice.status !== 'PENDING') {
                    setLoadError('Una factura pagada o anulada no se puede editar');
                    return;
                }

                setIsIssued(invoice.status === 'PENDING');
                setInvoiceNumber(invoice.number ?? '');

                const form = toForm(invoice);
                setCustomerId(form.customerId);
                setPaymentTerm(form.paymentTerm);
                setReference(form.reference);
                setNotes(form.notes);
                setWorkDescription(form.workDescription);
                setLines(form.lines);
                setBillingAddressId(invoice.billingAddressId != null ? String(invoice.billingAddressId) : '');
                setStoredRecipient({
                    customerId: form.customerId,
                    addressId: invoice.billingAddressId != null ? String(invoice.billingAddressId) : '',
                    address: invoice.billingStreet
                        ? `${invoice.billingStreet}, ${invoice.billingPostalCode} ${invoice.billingTown}`
                        : null,
                });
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

    // Al elegir cliente, todas las líneas pasan al IVA de ese cliente (se puede cambiar línea a línea).
    const handleCustomerChange = (newCustomerId) => {
        setCustomerId(newCustomerId);
        // La dirección elegida era del cliente anterior.
        setBillingAddressId('');

        const customer = customers.find((candidate) => String(candidate.id) === newCustomerId);
        if (customer) {
            setLines((prev) => prev.map((line) => ({ ...line, ivaType: customer.ivaType })));
        }
    };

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

    // Direcciones entre las que elegir: las del cliente. En una factura ya emitida que sigue con el mismo cliente,
    // la opción de su dirección actual muestra lo que la factura tiene guardado, que es lo que se conserva.
    const selectedCustomer = customers.find((customer) => String(customer.id) === customerId);
    const customerAddresses = [...(selectedCustomer?.addresses ?? [])].sort((a, b) => a.id - b.id);

    let addressOptions = customerAddresses.map((address) => ({
        value: String(address.id),
        label: `${address.alias ? `${address.alias}: ` : ''}${address.street}, ${address.postalCode} ${address.town}`,
    }));

    const keepsStored = isIssued && storedRecipient?.address && storedRecipient.customerId === customerId;
    if (keepsStored) {
        addressOptions = [
            { value: storedRecipient.addressId, label: `La que figura en la factura: ${storedRecipient.address}` },
            ...addressOptions.filter((option) => option.value !== storedRecipient.addressId),
        ];
    }

    // Lo elegido, si sigue siendo una opción; si no (cliente nuevo, dirección borrada), la primera.
    const effectiveAddressId = addressOptions.some((option) => option.value === billingAddressId)
        ? billingAddressId
        : (addressOptions[0]?.value ?? '');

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

        if (isIssued && !reason.trim()) {
            setError('Indica el motivo del cambio: quedará registrado en el historial');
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
            reference: toNull(reference),
            notes: toNull(notes),
            workDescription: toNull(workDescription),
            reason: isIssued ? reason.trim() : null,
            billingAddressId: effectiveAddressId ? Number(effectiveAddressId) : null,
            invoiceLines: lines.map((line) => ({
                itemId: Number(line.itemId),
                description: toNull(line.description),
                quantity: Number(line.quantity),
                unitPrice: line.unitPrice === '' ? null : Number(line.unitPrice),
                ivaType: line.ivaType,
            })),
        };

        try {
            const saved = isEditing
                ? await editSalesInvoice(id, payload)
                : await addSalesInvoice(payload);
            navigate(`/sales-invoices/${saved.id}`);
        } catch (err) {
            setError(err.response?.data?.message ?? 'No se ha podido guardar la factura');
        } finally {
            setSaving(false);
        }
    };

    if (customersLoading || itemsLoading || loadingInvoice) {
        return <p className="text-slate-500">Cargando...</p>;
    }

    if (loadError) {
        return (
            <div className="mx-auto max-w-4xl space-y-4">
                <p role="alert" className={alertClass}>{loadError}</p>
                <Link to="/sales-invoices" className="text-sm font-medium text-blue-600 hover:underline">
                    ← Volver a las facturas
                </Link>
            </div>
        );
    }

    return (
        <form onSubmit={handleSubmit} className="mx-auto max-w-4xl space-y-6">
            <div>
                <h2 className="text-2xl font-semibold">
                    {isIssued
                        ? `Editar factura ${invoiceNumber}`
                        : isEditing
                            ? 'Editar borrador de factura'
                            : 'Nueva factura de venta'}
                </h2>
                {!isIssued && (
                    <p className="mt-1 text-sm text-slate-500">
                        Se guarda como borrador, sin número. Podrás revisarla antes de emitirla.
                    </p>
                )}
            </div>

            {isIssued && (
                <section className="rounded-lg border border-amber-200 bg-amber-50 p-4 text-sm text-amber-900">
                    <p className="font-medium">Esta factura ya está emitida.</p>
                    <p className="mt-1">
                        Puedes modificarla, pero el cambio quedará registrado en su historial (quién, cuándo,
                        el motivo y qué ha cambiado). El número y la fecha de emisión no cambian, y el
                        vencimiento se recalcula con el nuevo total.
                    </p>
                    <div className="mt-3">
                        <Field label="Motivo del cambio (obligatorio)" htmlFor="reason">
                            <input
                                id="reason"
                                value={reason}
                                onChange={(e) => setReason(e.target.value)}
                                maxLength={500}
                                placeholder="Ej.: corrección de importes pedida por la aseguradora"
                                className={inputClass}
                            />
                        </Field>
                    </div>
                </section>
            )}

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

                    {customerId && (
                        <Field label="Dirección que sale en la factura" htmlFor="billingAddressId" className="sm:col-span-2">
                            {addressOptions.length === 0 ? (
                                <p className="text-sm text-amber-700">
                                    Este cliente no tiene direcciones: la factura saldrá sin dirección. Puedes añadirla
                                    en su ficha.
                                </p>
                            ) : (
                                <select
                                    id="billingAddressId"
                                    value={effectiveAddressId}
                                    onChange={(e) => setBillingAddressId(e.target.value)}
                                    className={inputClass}
                                >
                                    {addressOptions.map((option) => (
                                        <option key={option.value} value={option.value}>{option.label}</option>
                                    ))}
                                </select>
                            )}
                        </Field>
                    )}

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

                    <Field label="Referencia (opcional)" htmlFor="reference">
                        <input
                            id="reference"
                            value={reference}
                            onChange={(e) => setReference(e.target.value)}
                            maxLength={60}
                            placeholder="Nº de obra, de presupuesto..."
                            className={inputClass}
                        />
                    </Field>

                    <Field label="Notas" htmlFor="notes" className="sm:col-span-2">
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
                <h3 className="mb-1 text-base font-semibold">Trabajo realizado</h3>
                <p className="mb-3 text-sm text-slate-500">
                    Descripción del trabajo hecho. Puede ser larga; se respetan los saltos de línea.
                </p>
                <textarea
                    id="workDescription"
                    value={workDescription}
                    onChange={(e) => setWorkDescription(e.target.value)}
                    rows={8}
                    aria-label="Trabajo realizado"
                    className={inputClass}
                />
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
                    {saving ? 'Guardando...' : isEditing ? 'Guardar cambios' : 'Guardar borrador'}
                </button>
            </div>
        </form>
    );
}
