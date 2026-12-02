import { useEffect, useState } from 'react';
import { Save } from 'lucide-react';
import { getCompany, saveCompany } from '../api/company';
import CompanyLogoCard from '../components/CompanyLogoCard';
import Field from '../components/Field';
import PageHeader from '../components/PageHeader';
import { alertClass, buttonPrimary, cardClass, inputClass } from '../components/uiClasses';
import { formatProvince, PROVINCES } from '../constants/enums';
import { IBAN_ERROR, isValidIban, normalizeIban } from '../utils/iban';
import { TAX_ID_ERROR, isValidTaxId, normalizeTaxId } from '../utils/taxId';
import { toNull } from '../utils/text';

const emptyForm = {
    legalName: '',
    tradeName: '',
    taxId: '',
    address: '',
    postalCode: '',
    town: '',
    province: '',
    phone: '',
    email: '',
    website: '',
    iban: '',
    invoiceFooter: '',
};

// El servidor devuelve null en lo que no está rellenado; los campos del formulario siempre son texto.
const toForm = (company) =>
    Object.fromEntries(Object.keys(emptyForm).map((key) => [key, company[key] ?? '']));

export default function CompanyPage() {
    const [form, setForm] = useState(emptyForm);
    const [errors, setErrors] = useState({});
    const [loading, setLoading] = useState(true);
    const [loadError, setLoadError] = useState(null);
    const [error, setError] = useState(null);
    const [saved, setSaved] = useState(false);
    const [saving, setSaving] = useState(false);
    // Lo que hay guardado en el servidor (no lo que se está escribiendo).
    const [stored, setStored] = useState(null);

    useEffect(() => {
        getCompany()
            .then((company) => {
                setStored(company);
                setForm(toForm(company));
            })
            .catch((err) => {
                console.error(err);
                setLoadError('No se han podido cargar los datos de la empresa');
            })
            .finally(() => setLoading(false));
    }, []);

    const handleChange = (event) => {
        const { name, value } = event.target;

        setForm((prev) => ({ ...prev, [name]: value }));
        setErrors((prev) => ({ ...prev, [name]: undefined }));
        setSaved(false);
    };

    // Valida los campos con reglas propias. Devuelve los errores encontrados, por campo.
    const validate = () => {
        const found = {};

        if (!form.legalName.trim()) found.legalName = 'Indica la razón social o el nombre de la empresa';
        if (!isValidTaxId(form.taxId)) found.taxId = TAX_ID_ERROR;
        if (form.postalCode.trim() && !/^\d{5}$/.test(form.postalCode.trim())) {
            found.postalCode = 'El código postal tiene 5 cifras';
        }
        if (form.email.trim() && !/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(form.email.trim())) {
            found.email = 'El correo electrónico no es válido';
        }
        if (form.iban.trim() && !isValidIban(form.iban)) found.iban = IBAN_ERROR;

        return found;
    };

    const handleSubmit = async (event) => {
        event.preventDefault();
        setError(null);
        setSaved(false);

        const found = validate();
        setErrors(found);
        if (Object.keys(found).length > 0) return;

        setSaving(true);

        try {
            const company = await saveCompany({
                legalName: form.legalName.trim(),
                tradeName: toNull(form.tradeName),
                taxId: normalizeTaxId(form.taxId),
                address: toNull(form.address),
                postalCode: toNull(form.postalCode),
                town: toNull(form.town),
                province: form.province || null,
                phone: toNull(form.phone),
                email: toNull(form.email),
                website: toNull(form.website),
                iban: form.iban.trim() ? normalizeIban(form.iban) : null,
                invoiceFooter: toNull(form.invoiceFooter),
            });

            setStored(company);
            setForm(toForm(company));
            setSaved(true);
        } catch (err) {
            setError(err.response?.data?.message ?? 'No se han podido guardar los datos');
        } finally {
            setSaving(false);
        }
    };

    if (loading) return <p className="text-slate-500">Cargando...</p>;

    if (loadError) return <p role="alert" className={alertClass}>{loadError}</p>;

    const configured = Boolean(stored?.legalName && stored?.taxId);

    return (
        <div className="mx-auto max-w-3xl space-y-6">
            <PageHeader
                title="Datos de la empresa"
                subtitle="Los datos que salen en tus facturas. Los cambios, logotipo incluido, solo afectan a las facturas que emitas a partir de ahora."
            />

            {!configured && (
                <p className="rounded-xl border border-amber-200 bg-amber-50 px-4 py-3 text-sm text-amber-900">
                    Todavía no has rellenado los datos de tu empresa. Hasta que guardes la razón social y el NIF
                    no podrás imprimir las facturas emitidas.
                </p>
            )}

            <CompanyLogoCard canUpload={configured} initialHasLogo={Boolean(stored?.hasLogo)} />

            <form onSubmit={handleSubmit} className="space-y-6" noValidate>
            <section className={cardClass}>
                <h3 className="mb-4 text-base font-semibold">Identificación</h3>
                <div className="grid gap-4 sm:grid-cols-2">
                    <Field label="Razón social" htmlFor="legalName" error={errors.legalName} className="sm:col-span-2">
                        <input id="legalName" name="legalName" value={form.legalName} onChange={handleChange}
                            maxLength={150} className={inputClass} />
                    </Field>

                    <Field label="Nombre comercial (opcional)" htmlFor="tradeName">
                        <input id="tradeName" name="tradeName" value={form.tradeName} onChange={handleChange}
                            maxLength={150} className={inputClass} />
                    </Field>

                    <Field label="NIF / CIF" htmlFor="taxId" error={errors.taxId}>
                        <input
                            id="taxId"
                            name="taxId"
                            value={form.taxId}
                            onChange={handleChange}
                            onBlur={() => form.taxId.trim() && setForm((prev) => ({ ...prev, taxId: normalizeTaxId(prev.taxId) }))}
                            maxLength={20}
                            className={inputClass}
                        />
                    </Field>
                </div>
            </section>

            <section className={cardClass}>
                <h3 className="mb-4 text-base font-semibold">Dirección</h3>
                <div className="grid gap-4 sm:grid-cols-2">
                    <Field label="Dirección" htmlFor="address" className="sm:col-span-2">
                        <input id="address" name="address" value={form.address} onChange={handleChange}
                            maxLength={200} className={inputClass} />
                    </Field>

                    <Field label="Código postal" htmlFor="postalCode" error={errors.postalCode}>
                        <input id="postalCode" name="postalCode" value={form.postalCode} onChange={handleChange}
                            inputMode="numeric" maxLength={5} className={inputClass} />
                    </Field>

                    <Field label="Población" htmlFor="town">
                        <input id="town" name="town" value={form.town} onChange={handleChange}
                            maxLength={100} className={inputClass} />
                    </Field>

                    <Field label="Provincia" htmlFor="province">
                        <select id="province" name="province" value={form.province} onChange={handleChange} className={inputClass}>
                            <option value="">— Selecciona —</option>
                            {PROVINCES.map((province) => (
                                <option key={province} value={province}>{formatProvince(province)}</option>
                            ))}
                        </select>
                    </Field>
                </div>
            </section>

            <section className={cardClass}>
                <h3 className="mb-4 text-base font-semibold">Contacto y cobro</h3>
                <div className="grid gap-4 sm:grid-cols-2">
                    <Field label="Teléfono" htmlFor="phone">
                        <input id="phone" name="phone" value={form.phone} onChange={handleChange}
                            type="tel" maxLength={30} className={inputClass} />
                    </Field>

                    <Field label="Correo electrónico" htmlFor="email" error={errors.email}>
                        <input id="email" name="email" value={form.email} onChange={handleChange}
                            type="email" maxLength={150} className={inputClass} />
                    </Field>

                    <Field label="Web (opcional)" htmlFor="website">
                        <input id="website" name="website" value={form.website} onChange={handleChange}
                            maxLength={150} className={inputClass} />
                    </Field>

                    <Field label="IBAN (opcional)" htmlFor="iban" error={errors.iban}>
                        <input
                            id="iban"
                            name="iban"
                            value={form.iban}
                            onChange={handleChange}
                            maxLength={40}
                            placeholder="ES00 0000 0000 0000 0000 0000"
                            className={inputClass}
                        />
                        <p className="mt-1 text-xs text-slate-500">Saldrá en la factura para cobrar por transferencia.</p>
                    </Field>
                </div>
            </section>

            <section className={cardClass}>
                <h3 className="mb-1 text-base font-semibold">Pie de factura</h3>
                <p className="mb-3 text-sm text-slate-500">
                    Texto opcional al final de cada factura: inscripción en el registro, condiciones, un agradecimiento...
                </p>
                <textarea
                    id="invoiceFooter"
                    name="invoiceFooter"
                    value={form.invoiceFooter}
                    onChange={handleChange}
                    rows={4}
                    aria-label="Pie de factura"
                    className={inputClass}
                />
            </section>

            {error && <p role="alert" className={alertClass}>{error}</p>}
            {saved && (
                <p role="status" className="rounded-lg border border-green-200 bg-green-50 px-4 py-3 text-sm text-green-700">
                    Datos guardados.
                </p>
            )}

            <div className="flex justify-end">
                <button type="submit" disabled={saving} className={buttonPrimary}>
                    <Save size={16} aria-hidden="true" />
                    {saving ? 'Guardando...' : 'Guardar datos'}
                </button>
            </div>
            </form>
        </div>
    );
}
