import { useEffect, useState } from "react";
import { useItemStore } from "../store/itemStore";
import { normalize } from "../utils/text";
import { Link } from "react-router-dom";
import { formatCurrency } from "../utils/format";
import { alertClass, buttonPrimary, tableCardClass, tableHeadClass } from "../components/uiClasses";
import { Pencil, Plus, Trash2 } from "lucide-react";
import ClickableRow from "../components/ClickableRow";
import PageHeader from "../components/PageHeader";
import { IconButton, IconLink } from "../components/RowActions";
import SearchInput from "../components/SearchInput";



export default function ItemsPage() {

    const items = useItemStore((state) => state.items);
    const loading = useItemStore((state) => state.loading);
    const error = useItemStore((state) => state.error);
    const fetchItems = useItemStore((state) => state.fetchItems);
    const removeItem = useItemStore((state) => state.removeItem);

    const [search, setSearch] = useState('');
    const [deleteError, setDeleteError] = useState(null);

    useEffect(() => {
        fetchItems();
    }, [fetchItems]);

    const searchWord = normalize(search.trim());

    const filtered = items.filter((item) => {
        const fields = [
            item.name,
            item.brand,
            item.model,
            item.price
        ];

        return fields.some((value) => normalize(value).includes(searchWord));
    });

    const handleDelete = async (item) => {
        if (!window.confirm(`¿Borrar a ${item.name}?`))
            return;

        setDeleteError(null);

        try {
            await removeItem(item.id);
        } catch (err) {
            setDeleteError(err.response?.data?.message ?? 'No se ha podido borrar el artículo.');
        }
    }

    return (
        <section>
            <PageHeader
            title="Artículos"
            subtitle="El catálogo de artículos y servicios con su precio."
            action={
                <Link to="/items/new" className={buttonPrimary}>
                    <Plus size={18} aria-hidden="true" /> Nuevo artículo
                </Link>
            }
        />

        <SearchInput value={search} onChange={setSearch} placeholder="Buscar por nombre, marca, modelo o precio" />

        {loading && <p className="text-slate-500">Cargando...</p>}
        {error && <p role="alert" className={alertClass}>{error}</p>}
        {deleteError && <p role="alert" className={alertClass}>{deleteError}</p>}

        {!loading && !error && filtered.length === 0 && (
            <p className="rounded-lg border border-dashed border-slate-300 bg-white px-4 py-10 text-center text-slate-500">
                {items.length === 0
                    ? 'Todavía no hay artículos.'
                    : 'Ningún artículo coincide con la búsqueda.'}
            </p>
        )}
            {filtered.length > 0 && (
                        <div className={tableCardClass}>
                            <table className="min-w-full divide-y divide-slate-200 text-sm">
                                <thead className={tableHeadClass}>
                                    <tr>
                                        <th className="px-4 py-3">Artículo</th>
                                        <th className="px-4 py-3">Marca</th>
                                        <th className="px-4 py-3">Modelo</th>
                                        <th className="px-4 py-3">Precio</th>
                                        <th className="px-4 py-3">Acciones</th>
                                    </tr>
                                </thead>
                                <tbody className="divide-y divide-slate-100">
                                    {filtered.map((item) => (
                                        <ClickableRow key={item.id} to={`/items/${item.id}/edit`}>
                                            <td className="px-4 py-3 font-medium text-slate-900">{item.name}</td>
            
                                            <td className="px-4 py-3 text-slate-600">
                                                {item.brand ?? <span className="text-slate-400"></span>}
                                            </td>
            
                                            <td className="px-4 py-3 text-slate-600">
                                                {item.model ?? <span className="text-slate-400"></span>}
                                             </td>
            
                                            <td className="px-4 py-3 text-right text-slate-900">
                                                {formatCurrency(item.price)}
                                            </td>
            
                                            <td className="px-4 py-3">
                                                <div className="flex items-center gap-1">
                                                    <IconLink icon={Pencil} label="Editar" tone="primary" to={`/items/${item.id}/edit`} />
                                                    <IconButton icon={Trash2} label="Borrar" tone="danger" onClick={() => handleDelete(item)} />        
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