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

const saveBlob = (blob, fileName) => {
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');

    link.href = url;
    link.download = fileName;
    document.body.appendChild(link);
    link.click();
    link.remove();
    URL.revokeObjectURL(url);
};

// Las librerías pesan bastante: solo se descargan cuando alguien pulsa "Excel" o "PDF".
export async function exportExcel({ fileName, sheetName, title, subtitle, columns, rows, totals }) {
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

    const buffer = await workbook.xlsx.writeBuffer();

    saveBlob(
        new Blob([buffer], { type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet' }),
        `${fileName}.xlsx`
    );
}

export async function exportPdf({ fileName, title, subtitle, columns, rows, totals }) {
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

    doc.save(`${fileName}.pdf`);
}
