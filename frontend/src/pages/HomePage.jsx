import { Link, useNavigate } from 'react-router-dom';
import { CircleCheck, Clock, FileText, TriangleAlert, Wallet } from 'lucide-react';
import { useDashboardStore } from '../store/dashboardStore';
import { alertClass, cardClass, tableCardClass, tableHeadClass } from '../components/uiClasses';
import { daysSince, formatCurrency, formatDate } from '../utils/format';

// Tarjeta de una cifra. tone: 'neutral' | 'danger' | 'ok'. to: pantalla a la que lleva al hacer clic.
function StatCard({ title, amount, detail, icon: Icon, tone = 'neutral', to }) {
    const tones = {
        neutral: 'bg-blue-100 text-blue-700',
        danger: 'bg-red-50 text-red-600',
        ok: 'bg-green-50 text-green-700',
    };

    return (
        <Link
            to={to}
            className={`${cardClass} group flex items-start gap-4 transition hover:-translate-y-0.5 hover:shadow-md`}
        >
            <span className={`inline-flex h-11 w-11 shrink-0 items-center justify-center rounded-xl ${tones[tone]}`}>
                <Icon size={22} aria-hidden="true" />
            </span>
            <span className="min-w-0">
                <span className="block text-sm font-medium text-slate-500">{title}</span>
                <span className="mt-1 block text-2xl font-bold text-slate-900">{formatCurrency(amount)}</span>
                <span className="mt-0.5 block text-sm text-slate-500">{detail}</span>
            </span>
        </Link>
    );
}

const plural = (count, singular, pluralForm) => `${count} ${count === 1 ? singular : pluralForm}`;

// Lista de las facturas vencidas más antiguas. Cada fila lleva a la factura.
function OverdueTable({ title, partyHeader, items, basePath, emptyText }) {
    const navigate = useNavigate();

    return (
        <section>
            <h3 className="mb-3 text-base font-semibold text-slate-900">{title}</h3>

            {items.length === 0 ? (
                <p className="flex items-center gap-2 rounded-xl border border-dashed border-slate-300 bg-white px-4 py-6 text-sm text-slate-500">
                    <CircleCheck size={18} aria-hidden="true" className="text-green-700" /> {emptyText}
                </p>
            ) : (
                <div className={tableCardClass}>
                    <table className="min-w-full divide-y divide-slate-200 text-sm">
                        <thead className={tableHeadClass}>
                            <tr>
                                <th className="px-4 py-3">Factura</th>
                                <th className="px-4 py-3">{partyHeader}</th>
                                <th className="px-4 py-3">Venció</th>
                                <th className="px-4 py-3 text-right">Importe</th>
                            </tr>
                        </thead>
                        <tbody className="divide-y divide-slate-100">
                            {items.map((item) => (
                                <tr
                                    key={item.invoiceId}
                                    onClick={() => navigate(`${basePath}/${item.invoiceId}`)}
                                    className="cursor-pointer hover:bg-blue-50"
                                >
                                    <td className="px-4 py-3 font-medium text-slate-900">{item.number}</td>
                                    <td className="px-4 py-3 text-slate-700">{item.partyName}</td>
                                    <td className="px-4 py-3">
                                        <span className="text-slate-700">{formatDate(item.dueDate)}</span>
                                        <span className="ml-2 text-xs font-medium text-red-600">
                                            hace {plural(daysSince(item.dueDate), 'día', 'días')}
                                        </span>
                                    </td>
                                    <td className="px-4 py-3 text-right font-semibold text-slate-900">
                                        {formatCurrency(item.amount)}
                                    </td>
                                </tr>
                            ))}
                        </tbody>
                    </table>
                </div>
            )}
        </section>
    );
}

export default function HomePage() {
    const summary = useDashboardStore((state) => state.summary);
    const error = useDashboardStore((state) => state.error);

    return (
        <section className="space-y-8">
            <div>
                <h2 className="text-2xl font-bold text-slate-900">Resumen general</h2>
                <p className="mt-1 text-slate-500">Lo que hay pendiente de cobrar y de pagar, y lo que ya ha vencido.</p>
            </div>

            {error && <p role="alert" className={alertClass}>{error}</p>}
            {!summary && !error && <p className="text-slate-500">Cargando...</p>}

            {summary && (
                <>
                    {summary.staleDrafts > 0 && (
                        <Link
                            to="/sales-invoices"
                            className="flex items-center gap-3 rounded-xl border border-amber-200 bg-amber-50 px-4 py-3 text-sm text-amber-900 hover:brightness-95"
                        >
                            <FileText size={18} aria-hidden="true" />
                            <span>
                                Tienes <strong>{plural(summary.staleDrafts, 'borrador', 'borradores')}</strong> de
                                factura con más de 15 días sin emitir.
                            </span>
                        </Link>
                    )}

                    <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
                        <StatCard
                            title="Pendiente de cobro"
                            amount={summary.sales.pendingAmount}
                            detail={plural(summary.sales.pendingCount, 'factura de venta', 'facturas de venta')}
                            icon={Wallet}
                            to="/sales-invoices"
                        />
                        <StatCard
                            title="Cobros vencidos"
                            amount={summary.sales.overdueAmount}
                            detail={summary.sales.overdueCount > 0
                                ? plural(summary.sales.overdueCount, 'factura vencida', 'facturas vencidas')
                                : 'Nada vencido'}
                            icon={summary.sales.overdueCount > 0 ? TriangleAlert : CircleCheck}
                            tone={summary.sales.overdueCount > 0 ? 'danger' : 'ok'}
                            to="/sales-invoices"
                        />
                        <StatCard
                            title="Pendiente de pago"
                            amount={summary.purchases.pendingAmount}
                            detail={plural(summary.purchases.pendingCount, 'factura de compra', 'facturas de compra')}
                            icon={Clock}
                            to="/purchase-invoices"
                        />
                        <StatCard
                            title="Pagos vencidos"
                            amount={summary.purchases.overdueAmount}
                            detail={summary.purchases.overdueCount > 0
                                ? plural(summary.purchases.overdueCount, 'factura vencida', 'facturas vencidas')
                                : 'Nada vencido'}
                            icon={summary.purchases.overdueCount > 0 ? TriangleAlert : CircleCheck}
                            tone={summary.purchases.overdueCount > 0 ? 'danger' : 'ok'}
                            to="/purchase-invoices"
                        />
                    </div>

                    <div className="grid gap-8 xl:grid-cols-2">
                        <OverdueTable
                            title="Cobros vencidos más antiguos"
                            partyHeader="Cliente"
                            items={summary.sales.topOverdue}
                            basePath="/sales-invoices"
                            emptyText="Ninguna factura de venta vencida."
                        />
                        <OverdueTable
                            title="Pagos vencidos más antiguos"
                            partyHeader="Proveedor"
                            items={summary.purchases.topOverdue}
                            basePath="/purchase-invoices"
                            emptyText="Ninguna factura de compra vencida."
                        />
                    </div>
                </>
            )}
        </section>
    );
}
