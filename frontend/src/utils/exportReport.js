import { formatCurrency, formatDate } from './format';

/**
 * Exportación de listados a Excel y PDF, hecha en el navegador a partir de los datos que ya se ven en pantalla.
 *
 * columns: [{ header, key, type?: 'text' | 'money' | 'date', width?, value?: (row) => any }]
 *   - key: campo de la fila (o value, si hay que calcularlo).
 *   - money: importe, se alinea a la derecha y en Excel es un número real (se puede sumar).
 *   - date: fecha 'AAAA-MM-DD', se muestra como DD/MM/AAAA.
 * totals: fila de totales { [key]: importe }; la primera columna lleva la etiqueta "TOTAL".
 */

const rawValue = (column, row) => (column.value ? column.value(row) : row[column.key]);

// También lo usa la pantalla para pintar la tabla, así que lo que se ve es lo mismo que lo que se exporta.
export const textValue = (column, row) => {
    const value = rawValue(column, row);

    if (value == null || value === '') return '';
    if (column.type === 'money') return formatCurrency(value);
    if (column.type === 'date') return formatDate(value);

    return String(value);
};

const excelValue = (column, row) => {
    const value = rawValue(column, row);

    if (value == null || value === '') return null;
    if (column.type === 'money') return Number(value);

    return textValue(column, row);
};

// Lanza la descarga y devuelve { url, fileName }, para ofrecer además un enlace manual. La dirección no se libera
// aquí: algunos navegadores cancelan la descarga si desaparece nada más pulsar. La libera quien llama.
const saveBlob = (blob, fileName) => {
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');

    link.href = url;
    link.download = fileName;
    document.body.appendChild(link);
    link.click();
    link.remove();

    return { url, fileName };
};

// Las librerías pesan bastante: solo se descargan cuando alguien pulsa "Excel" o "PDF".
// El desglose de IVA (opcional) es una lista de { label, base, vat } que se añade debajo del listado.
const VAT_HEADERS = ['Tipo de IVA', 'Base imponible', 'Cuota de IVA'];

export async function exportExcel({ fileName, sheetName, title, subtitle, columns, rows, totals, vatBreakdown }) {
    const { default: ExcelJS } = await import('exceljs');

    const workbook = new ExcelJS.Workbook();
    const sheet = workbook.addWorksheet(sheetName);

    sheet.addRow([title]).font = { bold: true, size: 14 };
    if (subtitle) sheet.addRow([subtitle]);
    sheet.addRow([]);

    const headerRow = sheet.addRow(columns.map((column) => column.header));
    headerRow.font = { bold: true };
    headerRow.eachCell((cell) => {
        cell.fill = { type: 'pattern', pattern: 'solid', fgColor: { argb: 'FFE2E8F0' } };
    });

    rows.forEach((row) => sheet.addRow(columns.map((column) => excelValue(column, row))));

    if (totals) {
        const totalsRow = sheet.addRow(
            columns.map((column, index) => (index === 0 ? 'TOTAL' : totals[column.key] != null ? Number(totals[column.key]) : null))
        );
        totalsRow.font = { bold: true };
    }

    columns.forEach((column, index) => {
        const sheetColumn = sheet.getColumn(index + 1);

        sheetColumn.width = column.width ?? 16;
        if (column.type === 'money') sheetColumn.numFmt = '#,##0.00 "€"';
    });

    if (vatBreakdown?.length > 0) {
        sheet.addRow([]);
        sheet.addRow(['Desglose de IVA']).font = { bold: true, size: 12 };

        const vatHeader = sheet.addRow(VAT_HEADERS);
        vatHeader.font = { bold: true };
        vatHeader.eachCell((cell) => {
            cell.fill = { type: 'pattern', pattern: 'solid', fgColor: { argb: 'FFE2E8F0' } };
        });

        vatBreakdown.forEach((item) => {
            const row = sheet.addRow([item.label, Number(item.base), Number(item.vat)]);

            // Estas columnas son de otro tipo en el listado de arriba, así que el formato va celda a celda.
            row.getCell(2).numFmt = '#,##0.00 "€"';
            row.getCell(3).numFmt = '#,##0.00 "€"';
        });
    }

    const buffer = await workbook.xlsx.writeBuffer();

    return saveBlob(
        new Blob([buffer], { type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet' }),
        `${fileName}.xlsx`
    );
}

export async function exportPdf({ fileName, title, subtitle, columns, rows, totals, vatBreakdown }) {
    const { jsPDF } = await import('jspdf');
    const { default: autoTable } = await import('jspdf-autotable');

    const doc = new jsPDF({ orientation: 'landscape', unit: 'mm', format: 'a4' });

    doc.setFontSize(14);
    doc.text(title, 14, 15);

    if (subtitle) {
        doc.setFontSize(10);
        doc.text(subtitle, 14, 22);
    }

    const columnStyles = {};
    columns.forEach((column, index) => {
        if (column.type === 'money') columnStyles[index] = { halign: 'right' };
    });

    autoTable(doc, {
        startY: subtitle ? 27 : 21,
        head: [columns.map((column) => column.header)],
        body: rows.map((row) => columns.map((column) => textValue(column, row))),
        foot: totals
            ? [columns.map((column, index) => (index === 0 ? 'TOTAL' : totals[column.key] != null ? formatCurrency(totals[column.key]) : ''))]
            : undefined,
        showFoot: 'lastPage',
        styles: { fontSize: 8, cellPadding: 1.5 },
        headStyles: { fillColor: [51, 65, 85] },
        footStyles: { fillColor: [241, 245, 249], textColor: 20, fontStyle: 'bold' },
        columnStyles,
    });

    if (vatBreakdown?.length > 0) {
        // autoTable deja en doc.lastAutoTable dónde acabó la tabla; el desglose empieza justo debajo.
        const startY = (doc.lastAutoTable?.finalY ?? 30) + 10;

        doc.setFontSize(11);
        doc.text('Desglose de IVA', 14, startY);

        autoTable(doc, {
            startY: startY + 3,
            head: [VAT_HEADERS],
            body: vatBreakdown.map((item) => [item.label, formatCurrency(item.base), formatCurrency(item.vat)]),
            styles: { fontSize: 8, cellPadding: 1.5 },
            headStyles: { fillColor: [51, 65, 85] },
            columnStyles: { 1: { halign: 'right' }, 2: { halign: 'right' } },
            tableWidth: 120,
        });
    }

    return saveBlob(doc.output('blob'), `${fileName}.pdf`);
}
