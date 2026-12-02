// error (opcional): mensaje de validación que se muestra bajo el campo, en rojo.
export default function Field({ label, htmlFor, className = '', error, children }) {
    return (
        <div className={className}>
            <label htmlFor={htmlFor} className="mb-1 block text-sm font-medium text-slate-700">
                {label}
            </label>
            {children}
            {error && (
                <p id={`${htmlFor}-error`} role="alert" className="mt-1 text-sm text-red-600">
                    {error}
                </p>
            )}
        </div>
    );
}
