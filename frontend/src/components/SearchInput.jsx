import { Search } from 'lucide-react';
import { inputClass } from './uiClasses';

/** Campo de búsqueda con lupa. onChange recibe el texto, no el evento. */
export default function SearchInput({ value, onChange, placeholder, className = 'mb-4 max-w-md' }) {
    return (
        <div className={`relative w-full ${className}`}>
            <Search size={16} aria-hidden="true" className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-slate-400" />
            <input
                type="search"
                aria-label={placeholder}
                placeholder={placeholder}
                value={value}
                onChange={(event) => onChange(event.target.value)}
                className={`${inputClass} pl-9`}
            />
        </div>
    );
}
