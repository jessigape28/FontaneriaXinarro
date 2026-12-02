import { useEffect, useState } from 'react';
import { ImageUp, Trash2 } from 'lucide-react';
import { deleteCompanyLogo, getCompanyLogo, uploadCompanyLogo } from '../api/company';
import { buttonSecondary, cardClass } from './uiClasses';

const MAX_BYTES = 1_048_576;
const TYPES = ['image/png', 'image/jpeg'];

/**
 * Logotipo que sale en la cabecera de las facturas. Se sube y se quita al momento, aparte del formulario de datos.
 * canUpload: la empresa ya tiene datos guardados (el servidor lo exige). initialHasLogo: si ya hay uno.
 */
export default function CompanyLogoCard({ canUpload, initialHasLogo }) {
    const [hasLogo, setHasLogo] = useState(initialHasLogo);
    // Cambia al subir uno nuevo, para volver a pedir la imagen.
    const [version, setVersion] = useState(0);
    const [preview, setPreview] = useState(null);
    const [error, setError] = useState(null);
    const [busy, setBusy] = useState(false);

    useEffect(() => {
        if (!hasLogo) return undefined;

        let url = null;
        let cancelled = false;

        getCompanyLogo()
            .then((blob) => {
                if (cancelled) return;
                url = URL.createObjectURL(blob);
                setPreview(url);
            })
            .catch((err) => {
                console.error(err);
                if (!cancelled) setError('No se ha podido mostrar el logotipo');
            });

        return () => {
            cancelled = true;
            if (url) URL.revokeObjectURL(url);
        };
    }, [hasLogo, version]);

    const handleFile = async (event) => {
        const file = event.target.files?.[0];
        // Se vacía el campo para poder volver a elegir el mismo archivo.
        event.target.value = '';
        if (!file) return;

        setError(null);

        if (!TYPES.includes(file.type)) {
            setError('El logotipo tiene que ser una imagen PNG o JPEG');
            return;
        }
        if (file.size > MAX_BYTES) {
            setError('El logotipo pesa demasiado: el máximo es 1 MB');
            return;
        }

        setBusy(true);

        try {
            await uploadCompanyLogo(file);
            setHasLogo(true);
            setVersion((value) => value + 1);
        } catch (err) {
            setError(err.response?.data?.message ?? 'No se ha podido subir el logotipo');
        } finally {
            setBusy(false);
        }
    };

    const handleDelete = async () => {
        if (!window.confirm('¿Quitar el logotipo? Las facturas saldrán sin él.')) return;

        setError(null);
        setBusy(true);

        try {
            await deleteCompanyLogo();
            setHasLogo(false);
            setPreview(null);
        } catch (err) {
            setError(err.response?.data?.message ?? 'No se ha podido quitar el logotipo');
        } finally {
            setBusy(false);
        }
    };

    return (
        <section className={cardClass}>
            <h3 className="mb-1 text-base font-semibold">Logotipo</h3>
            <p className="mb-4 text-sm text-slate-500">
                Sale arriba a la izquierda en las facturas. Imagen PNG o JPEG de hasta 1 MB.
            </p>

            <div className="flex flex-wrap items-center gap-4">
                {/* Fondo blanco fijo, también en el tema oscuro: así se ve como en la factura impresa. */}
                <div className="flex h-24 w-52 items-center justify-center rounded-lg border border-dashed border-slate-300 bg-[#fff] p-2">
                    {hasLogo && preview ? (
                        <img src={preview} alt="Logotipo de la empresa" className="max-h-full max-w-full object-contain" />
                    ) : (
                        <span className="text-sm text-[#64748b]">Sin logotipo</span>
                    )}
                </div>

                <div className="flex flex-wrap gap-3">
                    <label
                        className={`${buttonSecondary} ${!canUpload || busy ? 'pointer-events-none opacity-60' : 'cursor-pointer'}`}
                    >
                        <ImageUp size={16} aria-hidden="true" />
                        {busy ? 'Un momento...' : hasLogo ? 'Cambiar logotipo' : 'Subir logotipo'}
                        <input
                            type="file"
                            accept="image/png,image/jpeg"
                            onChange={handleFile}
                            disabled={!canUpload || busy}
                            className="sr-only"
                        />
                    </label>

                    {hasLogo && (
                        <button type="button" onClick={handleDelete} disabled={busy} className={buttonSecondary}>
                            <Trash2 size={16} aria-hidden="true" /> Quitar
                        </button>
                    )}
                </div>
            </div>

            {!canUpload && (
                <p className="mt-3 text-sm text-amber-700">Guarda primero los datos de la empresa para subir el logotipo.</p>
            )}
            {error && <p role="alert" className="mt-3 text-sm font-medium text-red-600">{error}</p>}
        </section>
    );
}
