export const CUSTOMER_TYPES = [
    { value: 'INDIVIDUAL', label: 'Particular' },
    { value: 'COMPANY', label: 'Empresa' },
    { value: 'COMMUNITY', label: 'Comunidad' }
];

export const IVA_TYPES = [
    { value: 'EXEMPT', label: 'Exento (0%)' },
    { value: 'REDUCED_10', label: 'Reducido (10%)' },
    { value: 'GENERAL_21', label: 'General (21%)' }
];

export const PROVINCES = [
  'ALAVA', 'ALBACETE', 'ALICANTE', 'ALMERIA', 'ASTURIAS', 'AVILA', 'BADAJOZ',
  'BALEARES', 'BARCELONA', 'BURGOS', 'CACERES', 'CADIZ', 'CANTABRIA', 'CASTELLON',
  'CIUDAD_REAL', 'CORDOBA', 'CORUNA', 'CUENCA', 'GIRONA', 'GRANADA', 'GUADALAJARA',
  'GUIPUZCOA', 'HUELVA', 'HUESCA', 'JAEN', 'LEON', 'LERIDA', 'LUGO', 'MADRID', 'MALAGA',
  'MURCIA', 'NAVARRA', 'OURENSE', 'PALENCIA', 'PONTEVEDRA', 'LA_RIOJA',
  'SALAMANCA', 'SEGOVIA', 'SEVILLA', 'SORIA', 'TARRAGONA', 'TENERIFE',
  'LAS_PALMAS', 'TERUEL', 'TOLEDO', 'VALENCIA', 'VALLADOLID', 'VIZCAYA',
  'ZAMORA', 'ZARAGOZA', 'CEUTA', 'MELILLA',
];

export const PAYMENT_OPTION_LABELS = {
    TRANSFER: 'Transferencia',
    BIZUM: 'Bizum',
    DIRECT_DEBIT: 'Domiciliación bancaria',
    CASH: 'Efectivo'
}

export const TYPE_LABELS = {
    INDIVIDUAL: 'Particular',
    COMPANY: 'Empresa',
    COMMUNITY: 'Comunidad',
}

export const PAYMENT_OPTIONS = Object.entries(PAYMENT_OPTION_LABELS).map(
    ([value, label]) => ({ value, label })
);

export const INVOICE_STATUS_LABELS = {
    DRAFT: 'Borrador',
    PENDING: 'Pendiente',
    PAID: 'Pagada',
    CANCELLED: 'Anulada',
};

export const PAYMENT_TERM_LABELS = {
    CASH: 'Al contado',
    NET_15: '15 días',
    NET_30: '30 días',
    NET_60: '60 días',
};

export const IVA_TYPE_LABELS = {
    EXEMPT: 'Exento (0%)',
    REDUCED_10: 'Reducido (10%)',
    GENERAL_21: 'General (21%)',
};

// Porcentaje de cada tipo de IVA. Solo se usa para la vista previa de totales en el formulario:
// el importe definitivo siempre lo calcula el servidor.
export const IVA_RATES = {
    EXEMPT: 0,
    REDUCED_10: 10,
    GENERAL_21: 21,
};

export const PAYMENT_TERMS = Object.entries(PAYMENT_TERM_LABELS).map(
    ([value, label]) => ({ value, label })
);

export const formatProvince = (code) => 
    code
        .split('_')
        .map((word) => word.charAt(0) + word.slice(1).toLowerCase())
        .join(' ');

