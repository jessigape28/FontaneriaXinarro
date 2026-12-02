import { Building2, ChartColumn, FileText, LayoutDashboard, Package, ShieldCheck, ShoppingBag, Truck, Users } from 'lucide-react';

/**
 * Menú lateral. badge enlaza un elemento con su contador del resumen general ('sales' o 'purchases').
 * Cada grupo es una sección del menú, con su rótulo.
 */
export const NAV_GROUPS = [
    {
        label: 'Operaciones',
        items: [
            { to: '/', label: 'Resumen general', icon: LayoutDashboard, end: true },
            { to: '/sales-invoices', label: 'Facturas de venta', icon: FileText, badge: 'sales' },
            { to: '/purchase-invoices', label: 'Facturas de compra', icon: ShoppingBag, badge: 'purchases' },
            { to: '/reports', label: 'Listados', icon: ChartColumn },
        ],
    },
    {
        label: 'Directorio',
        items: [
            { to: '/customers', label: 'Clientes', icon: Users },
            { to: '/suppliers', label: 'Proveedores', icon: Truck },
            { to: '/items', label: 'Artículos', icon: Package },
            { to: '/property-administrators', label: 'Administradores', icon: ShieldCheck },
        ],
    },
    {
        label: 'Configuración',
        items: [
            { to: '/company', label: 'Datos de la empresa', icon: Building2 },
        ],
    },
];

const SECTIONS = [
    { prefix: '/sales-invoices', label: 'Facturas de venta' },
    { prefix: '/purchase-invoices', label: 'Facturas de compra' },
    { prefix: '/reports', label: 'Listados' },
    { prefix: '/customers', label: 'Clientes' },
    { prefix: '/suppliers', label: 'Proveedores' },
    { prefix: '/items', label: 'Artículos' },
    { prefix: '/property-administrators', label: 'Administradores de fincas' },
    { prefix: '/company', label: 'Datos de la empresa' },
    { prefix: '/profile', label: 'Mi perfil' },
];

/**
 * Migas de pan de una ruta: [{ label, to? }]. La última no lleva enlace.
 * "/customers/5/edit" → Clientes › Editar; "/sales-invoices/new" → Facturas de venta › Nueva.
 */
export const getCrumbs = (pathname) => {
    if (pathname === '/') return [{ label: 'Resumen general' }];

    const section = SECTIONS.find((item) => pathname === item.prefix || pathname.startsWith(`${item.prefix}/`));
    if (!section) return [];

    const rest = pathname.slice(section.prefix.length).split('/').filter(Boolean);
    if (rest.length === 0) return [{ label: section.label }];

    let last = 'Detalle';
    if (rest.at(-1) === 'new') last = 'Nuevo';
    if (rest.at(-1) === 'edit') last = 'Editar';

    return [{ label: section.label, to: section.prefix }, { label: last }];
};
