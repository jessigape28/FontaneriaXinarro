import { useEffect, useState } from "react";
import { useSupplierStore } from "../store/supplierStore";
import { normalize } from "../utils/text";
import { Link } from "react-router-dom";
import { alertClass, buttonPrimary, tableCardClass, tableHeadClass } from "../components/uiClasses";
import { Pencil, Plus, Trash2 } from "lucide-react";
import ClickableRow from "../components/ClickableRow";
import PageHeader from "../components/PageHeader";
import { IconButton, IconLink } from "../components/RowActions";
import SearchInput from "../components/SearchInput";
import { formatProvince, PAYMENT_OPTION_LABELS } from "../constants/enums";

export default function SuppliersPage() {

    const suppliers = useSupplierStore((state) => state.suppliers);
    const loading = useSupplierStore((state) => state.loading);
    const error = useSupplierStore((state) => state.error);
    const fetchSuppliers = useSupplierStore((state) => state.fetchSuppliers);
    const removeSupplier = useSupplierStore((state) => state.removeSupplier);

    const [search, setSearch] = useState('');
    const [deleteError, setDeleteError] = useState(null);

    useEffect(() => {
        fetchSuppliers();
    }, [fetchSuppliers]);

    const searchWord = normalize(search.trim());

    const filtered = suppliers.filter((supplier) => {
        const fields = [
            supplier.name, 
            supplier.cif
        ];

        return fields.some((value) => normalize(value).includes(searchWord));
    });

    const handleDelete = async (supplier) => {
        if (!window.confirm(`¿Borrar a ${supplier.name}?`))
            return;

        setDeleteError(null);

        try {
            await removeSupplier(supplier.id);
        } catch (err) {
            setDeleteError(err.response?.data?.message ?? 'No se ha podido borrar el proveedor');
        }
    }

    return (
        <section>
            <PageHeader
            title="Proveedores"
            subtitle="Los proveedores que te emiten facturas de compra."
            action={
                <Link to="/suppliers/new" className={buttonPrimary}>
                    <Plus size={18} aria-hidden="true" /> Nuevo proveedor
                </Link>
            }
        />

            <SearchInput value={search} onChange={setSearch} placeholder="Buscar por nombre o CIF" />

            {loading && <p className="text-slate-500">Cargando...</p>}
            {error && <p role="alert" className={alertClass}>{error}</p>}
            {deleteError && <p role="alert" className={alertClass}>{deleteError}</p>}

            {!loading && !error && filtered.length === 0 && (
                <p className="rounded-lg border border-dashed border-slate-300 bg-white px-4 py-10 text-center text-slate-500">
                    {suppliers.length === 0
                        ? 'Todavía no hay proveedores.'
                        : 'Ningún proveedor coincide con la búsqueda.'}
                </p>
            )}

            {filtered.length > 0 && (
                <div className={tableCardClass}>
                    <table className="min-w-full divide-y divide-slate-200 text-sm">
                        <thead className={tableHeadClass}>
                            <tr>
                                <th className="px-4 py-3">Proveedor</th>
                                <th className="px-4 py-3">Dirección</th>
                                <th className="px-4 py-3">Forma de pago</th>
                                <th className="hidden px-4 py-3 xl:table-cell">Creado por</th>
                                <th className="px-4 py-3">Acciones</th>
                            </tr>
                        </thead>
                        <tbody className="divide-y divide-slate-100">
                            {filtered.map((supplier) => (
                                <ClickableRow key={supplier.id} to={`/suppliers/${supplier.id}/edit`}>
                                    <td className="px-4 py-3 align-top">
                                        <div className="font-medium text-slate-900">
                                            {supplier.name}
                                        </div>
                                        <div className="text-xs text-slate-500">{supplier.cif}</div>
                                    </td>    
                                    <td className="px-4 py-3 align-top text-slate-600">
                                        <div>
                                            {supplier.address ?? <span className="text-slate-400"></span>}
                                        </div>
                                        <div className="text-xs text-slate-500">
                                            {[supplier.postalCode, supplier.province && formatProvince(supplier.province)]
                                                .filter(Boolean)
                                                .join(' ')}
                                        </div> 
                                    </td>
                                    
                                    
                                    <td className="px-4 py-3 align-top text-slate-600">
                                        {PAYMENT_OPTION_LABELS[supplier.paymentOption]}
                                    </td>
                                    <td className="hidden xl:table-cell px-4 py-3 align-top text-slate-500">
                                        {supplier.createdByUsername}
                                    </td>
                                    <td className="px-4 py-3 align-top">
                                    <div className="flex items-center gap-1">
                                        <IconLink icon={Pencil} label="Editar" tone="primary" to={`/suppliers/${supplier.id}/edit`} />
                                        <IconButton icon={Trash2} label="Borrar" tone="danger" onClick={() => handleDelete(supplier)} />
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