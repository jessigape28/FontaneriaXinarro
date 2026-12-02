import { getSalesInvoicePdf } from '../api/salesInvoices';

const DEFAULT_ERROR = 'No se ha podido generar el PDF';

// Si falla una petición que esperaba un archivo, el mensaje de error llega también como archivo: hay que leerlo.
const readError = async (error) => {
    try {
        const body = JSON.parse(await error.response.data.text());

        return body.message ?? DEFAULT_ERROR;
    } catch {
        return DEFAULT_ERROR;
    }
};

const fileNameOf = (invoice) => (invoice.number ? `${invoice.number}.pdf` : `Borrador-${invoice.id}.pdf`);

const saveFile = (url, fileName) => {
    const link = document.createElement('a');

    link.href = url;
    link.download = fileName;
    document.body.appendChild(link);
    link.click();
    link.remove();
};

const fetchPdfUrl = async (invoice) => {
    try {
        return URL.createObjectURL(await getSalesInvoicePdf(invoice.id));
    } catch (error) {
        throw new Error(await readError(error), { cause: error });
    }
};

/**
 * Abre el PDF de la factura en una pestaña nueva; desde el visor del navegador se imprime. Si el navegador
 * bloquea la pestaña, lo descarga. Lanza un Error con el mensaje del servidor si no se puede generar.
 */
export const openInvoicePdf = async (invoice) => {
    // La pestaña se abre ya, dentro del clic: abrirla después de esperar al servidor la bloquearía el navegador.
    const tab = window.open('', '_blank');
    if (tab) tab.document.body.textContent = 'Generando el PDF...';

    try {
        const url = await fetchPdfUrl(invoice);

        if (tab) tab.location.href = url;
        else saveFile(url, fileNameOf(invoice));

        // Se libera pasado un rato, dando tiempo a verlo e imprimirlo.
        setTimeout(() => URL.revokeObjectURL(url), 10 * 60 * 1000);
    } catch (error) {
        tab?.close();
        throw error;
    }
};

/** Descarga el PDF con el número de la factura como nombre. */
export const downloadInvoicePdf = async (invoice) => {
    const url = await fetchPdfUrl(invoice);

    saveFile(url, fileNameOf(invoice));
    setTimeout(() => URL.revokeObjectURL(url), 1000);
};
