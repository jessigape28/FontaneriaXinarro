import { useEffect, useId, useRef, useState } from "react";
import { normalize } from "../utils/text";
import { inputClass } from "./uiClasses";

// Con cientos de opciones solo se pintan las primeras; el resto se alcanza escribiendo.
const MAX_VISIBLE = 50;

/**
 * Desplegable con buscador. Cada opción es { value, label, detail?, searchText? }:
 * - label: texto principal (y el que se muestra una vez elegida).
 * - detail: línea secundaria más pequeña (opcional).
 * - searchText: texto sobre el que se busca; si falta, se busca en label.
 * onChange recibe el value elegido, como texto.
 */
export default function SearchSelect({
    id,
    options,
    value,
    onChange,
    placeholder = 'Buscar...',
    emptyText = 'Sin resultados',
}) {
    const listId = useId();
    const listRef = useRef(null);

    const [query, setQuery] = useState('');
    const [open, setOpen] = useState(false);
    const [highlighted, setHighlighted] = useState(0);

    const selected = options.find((option) => String(option.value) === String(value));

    const searchWord = normalize(query.trim());
    const matches = options.filter((option) =>
        normalize(option.searchText ?? option.label).includes(searchWord)
    );
    const visible = matches.slice(0, MAX_VISIBLE);

    // Mantiene a la vista la opción resaltada al moverse con las flechas.
    useEffect(() => {
        listRef.current?.children[highlighted]?.scrollIntoView({ block: 'nearest' });
    }, [highlighted, open]);

    const select = (option) => {
        onChange(String(option.value));
        setOpen(false);
        setQuery('');
    };

    const close = () => {
        setOpen(false);
        setQuery('');
    };

    const handleChange = (event) => {
        setQuery(event.target.value);
        setHighlighted(0);
        setOpen(true);
    };

    const handleKeyDown = (event) => {
        if (event.key === 'ArrowDown') {
            event.preventDefault();
            setOpen(true);
            setHighlighted((prev) => Math.min(prev + 1, visible.length - 1));
        } else if (event.key === 'ArrowUp') {
            event.preventDefault();
            setHighlighted((prev) => Math.max(prev - 1, 0));
        } else if (event.key === 'Enter' && open) {
            // Enter elige la opción resaltada, no envía el formulario.
            event.preventDefault();
            if (visible[highlighted]) select(visible[highlighted]);
        } else if (event.key === 'Escape') {
            close();
        }
    };

    return (
        <div className="relative">
            <input
                id={id}
                role="combobox"
                aria-expanded={open}
                aria-controls={listId}
                aria-autocomplete="list"
                aria-activedescendant={open && visible[highlighted] ? `${listId}-${highlighted}` : undefined}
                autoComplete="off"
                value={open ? query : (selected?.label ?? '')}
                placeholder={selected ? selected.label : placeholder}
                onChange={handleChange}
                onFocus={() => {
                    setOpen(true);
                    setQuery('');
                    setHighlighted(0);
                }}
                onBlur={close}
                onKeyDown={handleKeyDown}
                className={inputClass}
            />

            {open && (
                <ul
                    id={listId}
                    role="listbox"
                    ref={listRef}
                    className="absolute z-20 mt-1 max-h-64 w-full overflow-auto rounded-md border border-slate-200 bg-white py-1 text-sm shadow-lg"
                >
                    {visible.length === 0 && (
                        <li className="px-3 py-2 text-slate-500">{emptyText}</li>
                    )}

                    {visible.map((option, index) => (
                        <li
                            key={option.value}
                            id={`${listId}-${index}`}
                            role="option"
                            aria-selected={index === highlighted}
                            // onMouseDown y no onClick: el click llegaría tarde, después de que el
                            // input pierda el foco y cierre la lista.
                            onMouseDown={(event) => {
                                event.preventDefault();
                                select(option);
                            }}
                            onMouseEnter={() => setHighlighted(index)}
                            className={`cursor-pointer px-3 py-2 ${index === highlighted ? 'bg-blue-50' : ''}`}
                        >
                            <div className="text-slate-900">{option.label}</div>
                            {option.detail && (
                                <div className="text-xs text-slate-500">{option.detail}</div>
                            )}
                        </li>
                    ))}

                    {matches.length > MAX_VISIBLE && (
                        <li className="px-3 py-2 text-xs text-slate-400">
                            Mostrando {MAX_VISIBLE} de {matches.length}. Sigue escribiendo para afinar.
                        </li>
                    )}
                </ul>
            )}
        </div>
    );
}
