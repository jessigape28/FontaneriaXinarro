import { useEffect, useState } from 'react';
import { useCustomerStore } from '../store/customerStore';
import { Link } from 'react-router-dom';
import { formatProvince, TYPE_LABELS } from '../constants/enums';
import { normalize } from '../utils/text';
import { alertClass, TYPE_STYLES, buttonPrimary, tableCardClass, tableHeadClass } from "../components/uiClasses";
import { Pencil, Plus, Trash2 } from "lucide-react";
import ClickableRow from "../components/ClickableRow";
import PageHeader from "../components/PageHeader";
import { IconButton, IconLink } from "../components/RowActions";
import SearchInput from "../components/SearchInput";

export default function CustomersPage() {
    
    const customers = useCustomerStore((state) => state.customers);
    const loading = useCustomerStore((state) => state.loading);
    const error = useCustomerStore((state) => state.error);
    const fetchCustomers = useCustomerStore((state) => state.fetchCustomers);
    
    const [search, setSearch] = useState('');

    const removeCustomer = useCustomerStore((state) => state.removeCustomer);
    const [deleteError, setDeteleError] = useState(null);

    useEffect(() => {
        fetchCustomers();
    }, [fetchCustomers]);

    const searchWord = normalize(search.trim());

    const filtered = customers.filter((customer) => {
        const fields = [
            customer.name, 
            customer.surname, 
            customer.dniCif,
            ...customer.addresses.flatMap((address) => [
                address.alias,
                address.street,
                address.town,
                address.postalCode,
                formatProvince(address.province),
            ])
        ];

        return fields.some((value) => normalize(value).includes(searchWord));
    });

    const handleDelete = async (customer) => {
        if (!window.confirm(`¿Borrar a ${customer.name}?`))
        return;

        setDeteleError(null);
        try {
            await removeCustomer(customer.id);
        } catch (err) {
            setDeteleError(err.response?.data?.message ?? 'No se pudo borrar el cliente')
        }
    }

    return (
    <section>
        <PageHeader
            title="Clientes"
            subtitle="Particulares, empresas y comunidades a las que se emiten facturas de venta."
            action={
                <Link to="/customers/new" className={buttonPrimary}>
                    <Plus size={18} aria-hidden="true" /> Nuevo cliente
                </Link>
            }
        />

        <SearchInput value={search} onChange={setSearch} placeholder="Buscar por nombre, DNI/CIF o dirección" />

        {loading && <p className="text-slate-500">Cargando...</p>}
        {error && <p role="alert" className={alertClass}>{error}</p>}
        {deleteError && <p role="alert" className={alertClass}>{deleteError}</p>}

        {!loading && !error && filtered.length === 0 && (
            <p className="rounded-lg border border-dashed border-slate-300 bg-white px-4 py-10 text-center text-slate-500">
                {customers.length === 0
                    ? 'Todavía no hay clientes.'
                    : 'Ningún cliente coincide con la búsqueda.'}
            </p>
        )}

        {filtered.length > 0 && (
            <div className={tableCardClass}>
                <table className="min-w-full divide-y divide-slate-200 text-sm">
                    <thead className={tableHeadClass}>
                        <tr>
                            <th className="px-4 py-3">Cliente</th>
                            <th className="px-4 py-3">Tipo</th>
                            <th className="px-4 py-3">Contacto</th>
                            <th className="px-4 py-3">Direcciones</th>
                            <th className="hidden px-4 py-3 xl:table-cell">Administrador de fincas</th>
                            <th className="hidden px-4 py-3 xl:table-cell">Creado por</th>
                            <th className="px-4 py-3">Acciones</th>
                        </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-100">
                        {filtered.map((customer) => (
                            <ClickableRow key={customer.id} to={`/customers/${customer.id}/edit`}>
                                <td className="px-4 py-3 align-top">
                                    <div className="font-medium text-slate-900">
                                        {[customer.name, customer.surname].filter(Boolean).join(' ')}
                                    </div>
                                    <div className="text-xs text-slate-500">{customer.dniCif}</div>
                                </td>

                                <td className="px-4 py-3 align-top">
                                    <span
                                        className={`inline-block rounded-full px-2.5 py-0.5 text-xs font-medium ${TYPE_STYLES[customer.type]}`}
                                    >
                                        {TYPE_LABELS[customer.type]}
                                    </span>
                                </td>

                                <td className="px-4 py-3 align-top text-slate-600">
                                    <div>{customer.phone}</div>
                                    <div className="break-all text-xs text-slate-500">{customer.email}</div>
                                </td>

                                <td className="px-4 py-3 align-top text-slate-600">
                                    {customer.addresses.length === 0 ? (
                                        <span className="text-slate-400">—</span>
                                    ) : (
                                        <ul className="space-y-1">
                                            {customer.addresses.map((address) => (
                                                <li key={address.id}>
                                                    {address.street}, {address.town},{' '}
                                                    {formatProvince(address.province)}
                                                </li>
                                            ))}
                                        </ul>
                                    )}
                                </td>

                                <td className="hidden xl:table-cell px-4 py-3 align-top text-slate-600">
                                    {customer.propertyAdministratorName ?? (
                                        <span className="text-slate-400">—</span>
                                    )}
                                </td>

                                <td className="hidden xl:table-cell px-4 py-3 align-top text-slate-500">
                                    {customer.createdByUsername}
                                </td>

                                <td className="px-4 py-3 align-top">
                                    <div className="flex items-center gap-1">
                                        <IconLink icon={Pencil} label="Editar" tone="primary" to={`/customers/${customer.id}/edit`} />
                                        <IconButton icon={Trash2} label="Borrar" tone="danger" onClick={() => handleDelete(customer)} />
                                    </div>
                                </td>
                            </ClickableRow>
                        ))}
                    </tbody>
                </table>
            </div>
        )}
    </section>
)
}