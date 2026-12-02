import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { usePropertyAdministratorStore } from "../store/propertyAdministratorStore";
import { normalize } from "../utils/text";
import { alertClass, buttonPrimary, tableCardClass, tableHeadClass } from "../components/uiClasses";
import { Pencil, Plus, Trash2 } from "lucide-react";
import ClickableRow from "../components/ClickableRow";
import PageHeader from "../components/PageHeader";
import { IconButton, IconLink } from "../components/RowActions";
import SearchInput from "../components/SearchInput";

export default function PropertyAdministratorsPage() {

    const propertyAdministrators = usePropertyAdministratorStore((state) => state.propertyAdministrators);
    const loading = usePropertyAdministratorStore((state) => state.loading);
    const error = usePropertyAdministratorStore((state) => state.error);
    const fetchPropertyAdministrators = usePropertyAdministratorStore((state) => state.fetchPropertyAdministrators);
    const removePropertyAdministrator = usePropertyAdministratorStore((state) => state.removePropertyAdministrator);

    const [search, setSearch] = useState('');
    const [deleteError, setDeleteError] = useState(null);

    useEffect(() => {
        fetchPropertyAdministrators();
    }, [fetchPropertyAdministrators]);

    const searchWord = normalize(search.trim());

    const filtered = propertyAdministrators.filter((propertyAdministrator) => {
        const fields = [
            propertyAdministrator.name,
            propertyAdministrator.email,
            propertyAdministrator.phone,
        ];

        return fields.some((value) => normalize(value).includes(searchWord));
    });

    const handleDelete = async (propertyAdministrator) => {
        if (!window.confirm(`¿Borrar a ${propertyAdministrator.name}?`))
            return;

        setDeleteError(null);

        try {
            await removePropertyAdministrator(propertyAdministrator.id);
        } catch (err) {
            setDeleteError(err.response?.data?.message ?? 'No se ha podido borrar el administrador de fincas');
        }
    };

    return (
        <section>
            <PageHeader
            title="Administradores de fincas"
            subtitle="Las administraciones de fincas con las que trabajas."
            action={
                <Link to="/property-administrators/new" className={buttonPrimary}>
                    <Plus size={18} aria-hidden="true" /> Nuevo administrador
                </Link>
            }
        />

            <SearchInput value={search} onChange={setSearch} placeholder="Buscar por nombre, email o teléfono" />

            {loading && <p className="text-slate-500">Cargando...</p>}
            {error && <p role="alert" className={alertClass}>{error}</p>}
            {deleteError && <p role="alert" className={`${alertClass} mb-4`}>{deleteError}</p>}

            {!loading && !error && filtered.length === 0 && (
                <p className="rounded-lg border border-dashed border-slate-300 bg-white px-4 py-10 text-center text-slate-500">
                    {propertyAdministrators.length === 0
                        ? 'Todavía no hay administradores de fincas.'
                        : 'Ningún administrador coincide con la búsqueda.'}
                </p>
            )}

            {filtered.length > 0 && (
                <div className={tableCardClass}>
                    <table className="min-w-full divide-y divide-slate-200 text-sm">
                        <thead className={tableHeadClass}>
                            <tr>
                                <th className="px-4 py-3">Administrador</th>
                                <th className="px-4 py-3">Contacto</th>
                                <th className="px-4 py-3">Acciones</th>
                            </tr>
                        </thead>
                        <tbody className="divide-y divide-slate-100">
                            {filtered.map((propertyAdministrator) => (
                                <ClickableRow key={propertyAdministrator.id} to={`/property-administrators/${propertyAdministrator.id}/edit`}>
                                    <td className="px-4 py-3 align-top font-medium text-slate-900">
                                        {propertyAdministrator.name}
                                    </td>
                                    <td className="px-4 py-3 align-top text-slate-600">
                                        <div className="break-all">{propertyAdministrator.email}</div>
                                        <div className="text-xs text-slate-500">
                                            {propertyAdministrator.phone ?? <span className="text-slate-400">—</span>}
                                        </div>
                                    </td>
                                    <td className="px-4 py-3 align-top">
                                        <div className="flex items-center gap-1">
                                            <IconLink icon={Pencil} label="Editar" tone="primary" to={`/property-administrators/${propertyAdministrator.id}/edit`} />
                                            <IconButton icon={Trash2} label="Borrar" tone="danger" onClick={() => handleDelete(propertyAdministrator)} />
                                        </div>
                                    </td>
                                </ClickableRow>
                            ))}
                        </tbody>
                    </table>
                </div>
            )}
        </section>
    );
}
