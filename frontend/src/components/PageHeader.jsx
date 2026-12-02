/** Cabecera de una pantalla: título, explicación breve y, a la derecha, la acción principal. */
export default function PageHeader({ title, subtitle, action }) {
    return (
        <div className="mb-6 flex flex-wrap items-start justify-between gap-4">
            <div>
                <h2 className="text-2xl font-bold text-slate-900">{title}</h2>
                {subtitle && <p className="mt-1 text-slate-500">{subtitle}</p>}
            </div>
            {action}
        </div>
    );
}
