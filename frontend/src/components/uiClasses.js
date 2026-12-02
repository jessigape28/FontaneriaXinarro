export const inputClass =
    'w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 shadow-sm placeholder:text-slate-400 focus:border-blue-500 focus:outline-none focus:ring-2 focus:ring-blue-200';

export const cardClass =
    'rounded-xl border border-slate-200 bg-white p-6 shadow-sm';

// Tabla dentro de una tarjeta: borde redondeado y desplazamiento horizontal en pantallas estrechas.
export const tableCardClass =
    'overflow-x-auto rounded-xl border border-slate-200 bg-white shadow-sm';

export const tableHeadClass =
    'bg-slate-50 text-left text-xs font-semibold uppercase tracking-wide text-slate-500';

export const buttonPrimary =
    'inline-flex items-center justify-center gap-2 rounded-lg bg-[linear-gradient(135deg,#4f46e5,#7c3aed)] px-4 py-2 text-sm font-semibold text-white shadow-md shadow-indigo-500/25 transition hover:brightness-110 focus:outline-none focus:ring-2 focus:ring-blue-300 disabled:cursor-not-allowed disabled:opacity-60';

export const buttonSecondary =
    'inline-flex items-center justify-center gap-2 rounded-lg border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 shadow-sm transition hover:bg-slate-50 focus:outline-none focus:ring-2 focus:ring-blue-200 disabled:cursor-not-allowed disabled:opacity-60';

export const alertClass =
    'rounded-lg border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-700';


export const TYPE_STYLES = {
    INDIVIDUAL: 'bg-slate-100 text-slate-700',
    COMPANY: 'bg-blue-50 text-blue-700',
    COMMUNITY: 'bg-amber-50 text-amber-700',
};

export const INVOICE_STATUS_STYLES = {
    DRAFT: 'bg-slate-100 text-slate-700',
    PENDING: 'bg-amber-50 text-amber-700',
    PAID: 'bg-green-50 text-green-700',
    CANCELLED: 'bg-red-50 text-red-700',
};
