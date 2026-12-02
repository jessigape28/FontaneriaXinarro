package com.fontaneriaxinarro.backend.service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.openpdf.text.Chunk;
import org.openpdf.text.Document;
import org.openpdf.text.DocumentException;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.FontFactory;
import org.openpdf.text.Image;
import org.openpdf.text.PageSize;
import org.openpdf.text.Paragraph;
import org.openpdf.text.Phrase;
import org.openpdf.text.Rectangle;
import org.openpdf.text.pdf.BaseFont;
import org.openpdf.text.pdf.ColumnText;
import org.openpdf.text.pdf.PdfContentByte;
import org.openpdf.text.pdf.PdfGState;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfPageEventHelper;
import org.openpdf.text.pdf.PdfTemplate;
import org.openpdf.text.pdf.PdfWriter;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fontaneriaxinarro.backend.exception.ResourceNotFoundException;
import com.fontaneriaxinarro.backend.model.dto.CompanyDTO;
import com.fontaneriaxinarro.backend.model.dto.VatBreakdownDTO;
import com.fontaneriaxinarro.backend.model.entity.Customer;
import com.fontaneriaxinarro.backend.model.entity.IssuerSnapshot;
import com.fontaneriaxinarro.backend.model.entity.SalesInvoice;
import com.fontaneriaxinarro.backend.model.entity.SalesInvoiceLine;
import com.fontaneriaxinarro.backend.model.entity.SalesInvoicePayment;
import com.fontaneriaxinarro.backend.model.enums.InvoiceStatus;
import com.fontaneriaxinarro.backend.model.enums.IvaType;
import com.fontaneriaxinarro.backend.model.enums.PaymentOption;
import com.fontaneriaxinarro.backend.model.enums.PaymentTerm;
import com.fontaneriaxinarro.backend.model.enums.Province;
import com.fontaneriaxinarro.backend.repository.ISalesInvoiceRepository;

/**
 * Genera el PDF de una factura de venta: cabecera con los datos de la empresa (y su logotipo), destinatario, trabajo
 * realizado, líneas, desglose de IVA, vencimientos y pie. Es el mismo documento para verlo, imprimirlo, descargarlo
 * o, más adelante, enviarlo por correo.
 *
 * Se genera siempre a partir de los datos guardados. Los datos del destinatario salen de los que se fijaron en la
 * factura al emitirla, así que reimprimirla más adelante da el mismo resultado aunque el cliente haya cambiado.
 * Los borradores se pueden imprimir, con una marca "BORRADOR"; las anuladas llevan la marca "ANULADA".
 */
@Service
@Transactional(readOnly = true)
public class InvoicePdfService {

    /** El PDF y el nombre con el que ofrecerlo. */
    public record PdfDocument(String fileName, byte[] content) {}

    private static final Locale SPAIN = Locale.of("es", "ES");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private static final Color INK = new Color(30, 41, 59);
    private static final Color MUTED = new Color(100, 116, 139);
    private static final Color ACCENT = new Color(79, 70, 229);
    private static final Color PANEL = new Color(244, 246, 251);
    private static final Color LINE = new Color(215, 220, 232);

    private static final Font TEXT = FontFactory.getFont(FontFactory.HELVETICA, 9, Font.NORMAL, INK);
    private static final Font TEXT_BOLD = FontFactory.getFont(FontFactory.HELVETICA, 9, Font.BOLD, INK);
    private static final Font SMALL = FontFactory.getFont(FontFactory.HELVETICA, 8, Font.NORMAL, MUTED);
    private static final Font LABEL = FontFactory.getFont(FontFactory.HELVETICA, 7.5f, Font.BOLD, MUTED);
    private static final Font COMPANY = FontFactory.getFont(FontFactory.HELVETICA, 13, Font.BOLD, INK);
    private static final Font TITLE = FontFactory.getFont(FontFactory.HELVETICA, 20, Font.BOLD, ACCENT);
    private static final Font HEAD = FontFactory.getFont(FontFactory.HELVETICA, 8, Font.BOLD, Color.WHITE);
    private static final Font TOTAL = FontFactory.getFont(FontFactory.HELVETICA, 12, Font.BOLD, INK);

    private final ISalesInvoiceRepository salesInvoiceRepository;
    private final CompanyService companyService;

    public InvoicePdfService(ISalesInvoiceRepository salesInvoiceRepository, CompanyService companyService) {
        this.salesInvoiceRepository = salesInvoiceRepository;
        this.companyService = companyService;
    }

    public PdfDocument salesInvoicePdf(Long invoiceId) {
        SalesInvoice invoice = salesInvoiceRepository.findById(invoiceId)
                .orElseThrow(() -> new ResourceNotFoundException("SalesInvoice not found: " + invoiceId));

        boolean draft = invoice.getStatus() == InvoiceStatus.DRAFT;

        // Los datos de la empresa fijados al emitir la factura; los borradores usan los actuales.
        IssuerSnapshot issuer = invoice.getIssuer();

        // Una factura emitida sin los datos del emisor no es una factura válida; un borrador sí se puede ver.
        if (!draft && issuer == null && !companyService.isConfigured()) {
            throw new IllegalArgumentException(
                    "Rellena los datos de la empresa (razón social y NIF) antes de imprimir facturas emitidas");
        }

        byte[] content = issuer != null
                ? render(invoice, companyOf(issuer), logoOf(issuer))
                : render(invoice, companyService.get(), companyService.findLogo());
        String fileName = draft ? "Borrador-" + invoice.getId() + ".pdf" : invoice.getNumber() + ".pdf";

        return new PdfDocument(fileName, content);
    }

    private CompanyDTO companyOf(IssuerSnapshot issuer) {
        return new CompanyDTO(issuer.getLegalName(), issuer.getTradeName(), issuer.getTaxId(), issuer.getAddress(),
                issuer.getPostalCode(), issuer.getTown(), issuer.getProvince(), issuer.getPhone(), issuer.getEmail(),
                issuer.getWebsite(), issuer.getIban(), issuer.getInvoiceFooter());
    }

    private Optional<CompanyService.Logo> logoOf(IssuerSnapshot issuer) {
        return Optional.ofNullable(issuer.getLogo())
                .map(logo -> new CompanyService.Logo(logo, issuer.getLogoContentType()));
    }

    // ------------------------------------------------------------------------------------------------ documento

    private byte[] render(SalesInvoice invoice, CompanyDTO company, Optional<CompanyService.Logo> logo) {
        boolean hasFooter = company.invoiceFooter() != null;
        String watermark = switch (invoice.getStatus()) {
            case DRAFT -> "BORRADOR";
            case CANCELLED -> "ANULADA";
            default -> null;
        };

        Document document = new Document(PageSize.A4, 40, 40, 40, hasFooter ? 95 : 60);
        ByteArrayOutputStream out = new ByteArrayOutputStream();

        try {
            PdfWriter writer = PdfWriter.getInstance(document, out);
            writer.setPageEvent(new PageDecorations(watermark, hasFooter ? company.invoiceFooter() : null));

            document.addTitle(invoice.getNumber() != null ? "Factura " + invoice.getNumber() : "Borrador de factura");
            if (company.legalName() != null) {
                document.addAuthor(company.legalName());
            }
            document.addCreator("Fontanería Xinarro");
            document.open();

            document.add(header(invoice, company, logo));
            document.add(recipientAndTerms(invoice));

            if (invoice.getWorkDescription() != null) {
                document.add(workDescription(invoice.getWorkDescription()));
            }

            document.add(linesTable(invoice));
            document.add(totals(invoice));

            PdfPTable payments = paymentsBlock(invoice, company);
            if (payments != null) {
                document.add(payments);
            }

            if (invoice.getNotes() != null && !invoice.getNotes().isBlank()) {
                document.add(labelledText("OBSERVACIONES", invoice.getNotes().strip()));
            }

            document.close();
        } catch (DocumentException | IOException e) {
            throw new IllegalStateException("No se ha podido generar el PDF de la factura", e);
        }

        return out.toByteArray();
    }

    private PdfPTable header(SalesInvoice invoice, CompanyDTO company, Optional<CompanyService.Logo> logo)
            throws DocumentException, IOException {
        PdfPTable table = new PdfPTable(new float[] { 3f, 2f });
        table.setWidthPercentage(100);

        // Izquierda: logotipo y datos de la empresa.
        PdfPCell left = plainCell();

        if (logo.isPresent()) {
            Image image = Image.getInstance(logo.get().data());
            image.scaleToFit(150, 60);
            left.addElement(image);
            left.addElement(spacer(4));
        }

        if (company.legalName() != null) {
            left.addElement(new Paragraph(company.legalName(), COMPANY));
        } else {
            left.addElement(new Paragraph("(Datos de la empresa sin rellenar)", SMALL));
        }

        if (company.tradeName() != null && !company.tradeName().equals(company.legalName())) {
            left.addElement(new Paragraph(company.tradeName(), TEXT));
        }
        if (company.taxId() != null) {
            left.addElement(new Paragraph("NIF: " + company.taxId(), TEXT));
        }
        if (company.address() != null) {
            left.addElement(new Paragraph(company.address(), TEXT));
        }

        String place = placeLine(company.postalCode(), company.town(), company.province());
        if (!place.isEmpty()) {
            left.addElement(new Paragraph(place, TEXT));
        }

        List<String> contact = new ArrayList<>();
        if (company.phone() != null) {
            contact.add("Tel. " + company.phone());
        }
        if (company.email() != null) {
            contact.add(company.email());
        }
        if (company.website() != null) {
            contact.add(company.website());
        }
        if (!contact.isEmpty()) {
            left.addElement(new Paragraph(String.join("  ·  ", contact), SMALL));
        }

        table.addCell(left);

        // Derecha: tipo de documento, número y fecha.
        PdfPCell right = plainCell();
        boolean rectification = invoice.getRectifiedInvoice() != null;
        boolean draft = invoice.getStatus() == InvoiceStatus.DRAFT;

        right.addElement(aligned(rectification ? "FACTURA RECTIFICATIVA" : "FACTURA", rectification ? 15 : 20, Element.ALIGN_RIGHT));

        if (draft) {
            right.addElement(aligned("BORRADOR - sin número ni validez", TEXT_BOLD, Element.ALIGN_RIGHT));
        } else {
            right.addElement(aligned("Nº " + invoice.getNumber(), TEXT_BOLD, Element.ALIGN_RIGHT));
        }

        right.addElement(aligned(draft
                ? "Creado el " + date(invoice.getCreatedAt())
                : "Fecha: " + date(invoice.getIssueDate()), TEXT, Element.ALIGN_RIGHT));

        if (rectification) {
            right.addElement(spacer(4));
            right.addElement(aligned("Rectifica la factura " + invoice.getRectifiedInvoice().getNumber(), TEXT, Element.ALIGN_RIGHT));
            if (invoice.getRectificationReason() != null) {
                right.addElement(aligned("Motivo: " + invoice.getRectificationReason(), SMALL, Element.ALIGN_RIGHT));
            }
        }

        table.addCell(right);
        table.setSpacingAfter(16);

        return table;
    }

    private PdfPTable recipientAndTerms(SalesInvoice invoice) {
        PdfPTable table = new PdfPTable(new float[] { 3f, 2f });
        table.setWidthPercentage(100);

        // Destinatario: lo guardado en la factura; si es una factura anterior a esa función, los datos actuales del cliente.
        Customer customer = invoice.getCustomer();
        String name = invoice.getBillingName() != null ? invoice.getBillingName() : fullName(customer);
        String taxId = invoice.getBillingName() != null ? invoice.getBillingTaxId() : customer.getDniCif();
        boolean snapshot = invoice.getBillingName() != null;

        String street = snapshot ? invoice.getBillingStreet()
                : customer.getAddresses().stream().min(Comparator.comparing(a -> a.getId())).map(a -> a.getStreet()).orElse(null);
        String place = snapshot
                ? placeLine(invoice.getBillingPostalCode(), invoice.getBillingTown(), invoice.getBillingProvince())
                : customer.getAddresses().stream().min(Comparator.comparing(a -> a.getId()))
                        .map(a -> placeLine(a.getPostalCode(), a.getTown(), a.getProvince())).orElse("");

        PdfPCell recipient = panelCell();
        recipient.addElement(new Paragraph("CLIENTE", LABEL));
        recipient.addElement(new Paragraph(name, TEXT_BOLD));
        if (taxId != null) {
            recipient.addElement(new Paragraph("NIF/CIF: " + taxId, TEXT));
        }
        if (street != null) {
            recipient.addElement(new Paragraph(street, TEXT));
        }
        if (!place.isEmpty()) {
            recipient.addElement(new Paragraph(place, TEXT));
        }
        table.addCell(recipient);

        PdfPCell terms = panelCell();
        terms.addElement(new Paragraph("DATOS DE LA FACTURA", LABEL));
        if (invoice.getReference() != null) {
            terms.addElement(new Paragraph("Referencia: " + invoice.getReference(), TEXT));
        }
        if (invoice.getPaymentTerm() != null && invoice.getRectifiedInvoice() == null) {
            terms.addElement(new Paragraph("Forma de pago: " + termLabel(invoice.getPaymentTerm()), TEXT));
        }
        if (invoice.getIssueDate() != null) {
            terms.addElement(new Paragraph("Fecha de emisión: " + date(invoice.getIssueDate()), TEXT));
        }
        table.addCell(terms);

        table.setSpacingAfter(14);

        return table;
    }

    private PdfPTable workDescription(String text) {
        PdfPTable table = new PdfPTable(1);
        table.setWidthPercentage(100);

        PdfPCell cell = plainCell();
        cell.addElement(new Paragraph("TRABAJO REALIZADO", LABEL));

        Paragraph body = new Paragraph(text.strip(), TEXT);
        body.setLeading(12);
        body.setSpacingBefore(3);
        cell.addElement(body);

        table.addCell(cell);
        table.setSpacingAfter(14);

        return table;
    }

    private PdfPTable linesTable(SalesInvoice invoice) {
        PdfPTable table = new PdfPTable(new float[] { 5.4f, 0.9f, 1.5f, 0.9f, 1.6f });
        table.setWidthPercentage(100);
        table.setHeaderRows(1);

        String[] titles = { "DESCRIPCIÓN", "CANT.", "PRECIO", "IVA", "IMPORTE" };
        for (int i = 0; i < titles.length; i++) {
            PdfPCell cell = new PdfPCell(new Phrase(titles[i], HEAD));
            cell.setBackgroundColor(INK);
            cell.setBorder(Rectangle.NO_BORDER);
            cell.setPadding(5);
            cell.setHorizontalAlignment(i == 0 ? Element.ALIGN_LEFT : Element.ALIGN_RIGHT);
            table.addCell(cell);
        }

        for (SalesInvoiceLine line : invoice.getLines()) {
            table.addCell(lineCell(line.getDescription(), Element.ALIGN_LEFT));
            table.addCell(lineCell(String.valueOf(line.getQuantity()), Element.ALIGN_RIGHT));
            table.addCell(lineCell(money(line.getUnitPrice()), Element.ALIGN_RIGHT));
            table.addCell(lineCell(percentage(line.getIvaType()), Element.ALIGN_RIGHT));
            table.addCell(lineCell(money(line.getSubtotal()), Element.ALIGN_RIGHT));
        }

        table.setSpacingAfter(10);

        return table;
    }

    private PdfPTable totals(SalesInvoice invoice) {
        PdfPTable table = new PdfPTable(new float[] { 2.2f, 1.3f });
        table.setWidthPercentage(46);
        table.setHorizontalAlignment(Element.ALIGN_RIGHT);

        table.addCell(totalCell("Base imponible", TEXT, Element.ALIGN_LEFT, false));
        table.addCell(totalCell(money(invoice.getSubtotal()), TEXT, Element.ALIGN_RIGHT, false));

        // Una fila de IVA por cada tipo que aparece en la factura.
        VatBreakdownBuilder builder = new VatBreakdownBuilder();
        invoice.getLines().forEach(line -> builder.add(line.getIvaType(), line.getSubtotal()));

        for (VatBreakdownDTO group : builder.build()) {
            String label = group.ivaType() == IvaType.EXEMPT
                    ? "IVA 0 % (exento)"
                    : "IVA " + group.ivaType().getPorcentaje().stripTrailingZeros().toPlainString() + " % sobre "
                            + money(group.base());

            table.addCell(totalCell(label, TEXT, Element.ALIGN_LEFT, false));
            table.addCell(totalCell(money(group.vat()), TEXT, Element.ALIGN_RIGHT, false));
        }

        table.addCell(totalCell("TOTAL", TOTAL, Element.ALIGN_LEFT, true));
        table.addCell(totalCell(money(invoice.getTotal()), TOTAL, Element.ALIGN_RIGHT, true));

        table.setSpacingAfter(16);

        return table;
    }

    // Forma de pago, vencimientos y cuenta de cobro. Sin bloque si no hay nada que mostrar (rectificativas, borradores).
    private PdfPTable paymentsBlock(SalesInvoice invoice, CompanyDTO company) {
        List<SalesInvoicePayment> payments = invoice.getPayments().stream()
                .sorted(Comparator.comparing(SalesInvoicePayment::getDueDate)
                        .thenComparing(SalesInvoicePayment::getId))
                .toList();

        // Una rectificativa compensa a la original: no hay nada que cobrar, así que no lleva vencimientos ni cuenta.
        if (invoice.getRectifiedInvoice() != null || (payments.isEmpty() && company.iban() == null)) {
            return null;
        }

        PdfPTable table = new PdfPTable(1);
        table.setWidthPercentage(100);

        PdfPCell cell = panelCell();
        cell.addElement(new Paragraph("VENCIMIENTOS Y FORMA DE PAGO", LABEL));

        for (SalesInvoicePayment payment : payments) {
            String state = payment.isPaid()
                    ? "  (pagado el " + date(payment.getPaymentDate()) + paidWith(payment.getMethod()) + ")"
                    : "";

            cell.addElement(new Paragraph(date(payment.getDueDate()) + "  -  " + money(payment.getAmount()) + state, TEXT));
        }

        if (company.iban() != null) {
            Paragraph iban = new Paragraph("Pago por transferencia a: " + formatIban(company.iban()), TEXT_BOLD);
            iban.setSpacingBefore(payments.isEmpty() ? 0 : 4);
            cell.addElement(iban);
        }

        table.addCell(cell);
        table.setSpacingAfter(10);

        return table;
    }

    private PdfPTable labelledText(String label, String text) {
        PdfPTable table = new PdfPTable(1);
        table.setWidthPercentage(100);

        PdfPCell cell = plainCell();
        cell.addElement(new Paragraph(label, LABEL));

        Paragraph body = new Paragraph(text, TEXT);
        body.setLeading(12);
        cell.addElement(body);

        table.addCell(cell);
        table.setSpacingAfter(8);

        return table;
    }

    // ------------------------------------------------------------------------------------------- piezas pequeñas

    private PdfPCell plainCell() {
        PdfPCell cell = new PdfPCell();
        cell.setBorder(Rectangle.NO_BORDER);
        cell.setPadding(0);

        return cell;
    }

    private PdfPCell panelCell() {
        PdfPCell cell = new PdfPCell();
        cell.setBackgroundColor(PANEL);
        cell.setBorder(Rectangle.NO_BORDER);
        cell.setPadding(9);

        return cell;
    }

    private PdfPCell lineCell(String text, int alignment) {
        PdfPCell cell = new PdfPCell(new Phrase(text == null ? "" : text, TEXT));
        cell.setBorder(Rectangle.BOTTOM);
        cell.setBorderColor(LINE);
        cell.setBorderWidth(0.5f);
        cell.setPadding(5);
        cell.setHorizontalAlignment(alignment);

        return cell;
    }

    private PdfPCell totalCell(String text, Font font, int alignment, boolean emphasised) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setBorder(emphasised ? Rectangle.TOP : Rectangle.NO_BORDER);
        cell.setBorderColor(ACCENT);
        cell.setBorderWidth(1.2f);
        cell.setPadding(4);
        cell.setHorizontalAlignment(alignment);

        return cell;
    }

    private Paragraph aligned(String text, Font font, int alignment) {
        Paragraph paragraph = new Paragraph(text, font);
        paragraph.setAlignment(alignment);

        return paragraph;
    }

    private Paragraph aligned(String text, float size, int alignment) {
        return aligned(text, FontFactory.getFont(FontFactory.HELVETICA, size, Font.BOLD, ACCENT), alignment);
    }

    private Paragraph spacer(float height) {
        Paragraph paragraph = new Paragraph(" ", FontFactory.getFont(FontFactory.HELVETICA, height));
        paragraph.setLeading(height);

        return paragraph;
    }

    // ------------------------------------------------------------------------------------------------ formatos

    private String money(BigDecimal value) {
        DecimalFormat format = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(SPAIN));

        return format.format(value) + " €";
    }

    private String date(LocalDate value) {
        return value == null ? "" : value.format(DATE);
    }

    private String percentage(IvaType ivaType) {
        return ivaType.getPorcentaje().stripTrailingZeros().toPlainString() + " %";
    }

    private String fullName(Customer customer) {
        return customer.getSurname() == null || customer.getSurname().isBlank()
                ? customer.getName()
                : customer.getName() + " " + customer.getSurname();
    }

    // "28001 Madrid (Madrid)": código postal, población y provincia, sin los huecos que falten.
    private String placeLine(String postalCode, String town, Province province) {
        List<String> parts = new ArrayList<>();

        if (postalCode != null) {
            parts.add(postalCode);
        }
        if (town != null) {
            parts.add(town);
        }

        String line = String.join(" ", parts);

        if (province != null) {
            String name = province.name().replace('_', ' ');
            String pretty = name.charAt(0) + name.substring(1).toLowerCase(SPAIN);
            line = line.isEmpty() ? pretty : line + " (" + pretty + ")";
        }

        return line;
    }

    private String termLabel(PaymentTerm term) {
        return switch (term) {
            case CASH -> "Al contado";
            case NET_15 -> "A 15 días";
            case NET_30 -> "A 30 días";
            case NET_60 -> "A 60 días";
        };
    }

    private String paidWith(PaymentOption method) {
        if (method == null) {
            return "";
        }

        return switch (method) {
            case TRANSFER -> ", transferencia";
            case BIZUM -> ", Bizum";
            case DIRECT_DEBIT -> ", domiciliación";
            case CASH -> ", efectivo";
        };
    }

    // ES91 2100 0418 ...: en grupos de cuatro, como se lee mejor.
    private String formatIban(String iban) {
        return iban.replaceAll("(.{4})", "$1 ").trim();
    }

    // ------------------------------------------------------------------------------------ marca, pie y páginas

    /** Marca de agua (borrador / anulada), pie con el texto de la empresa y "Página n de N". */
    private static class PageDecorations extends PdfPageEventHelper {

        private final String watermark;
        private final String footer;
        private PdfTemplate totalPages;
        private BaseFont baseFont;

        PageDecorations(String watermark, String footer) {
            this.watermark = watermark;
            this.footer = footer;
        }

        @Override
        public void onOpenDocument(PdfWriter writer, Document document) {
            try {
                baseFont = BaseFont.createFont(BaseFont.HELVETICA, BaseFont.WINANSI, BaseFont.NOT_EMBEDDED);
            } catch (DocumentException | IOException e) {
                throw new IllegalStateException(e);
            }

            totalPages = writer.getDirectContent().createTemplate(30, 12);
        }

        @Override
        public void onEndPage(PdfWriter writer, Document document) {
            Rectangle page = document.getPageSize();

            if (watermark != null) {
                // Debajo del contenido, en gris muy claro y en diagonal.
                PdfContentByte under = writer.getDirectContentUnder();
                PdfGState state = new PdfGState();
                state.setFillOpacity(0.10f);

                under.saveState();
                under.setGState(state);
                under.beginText();
                under.setFontAndSize(baseFont, 95);
                under.setColorFill(new Color(80, 80, 110));
                under.showTextAligned(Element.ALIGN_CENTER, watermark,
                        page.getWidth() / 2, page.getHeight() / 2, 45);
                under.endText();
                under.restoreState();
            }

            PdfContentByte over = writer.getDirectContent();

            if (footer != null) {
                ColumnText text = new ColumnText(over);
                text.setSimpleColumn(40, 36, page.getWidth() - 40, 84);
                Paragraph paragraph = new Paragraph(footer, FontFactory.getFont(FontFactory.HELVETICA, 7.5f, Font.NORMAL, MUTED));
                paragraph.setAlignment(Element.ALIGN_CENTER);
                text.addElement(paragraph);

                try {
                    text.go();
                } catch (DocumentException e) {
                    throw new IllegalStateException(e);
                }
            }

            String label = "Página " + writer.getPageNumber() + " de ";
            float size = 7.5f;
            float labelWidth = baseFont.getWidthPoint(label, size);
            float x = page.getWidth() / 2 - (labelWidth + 8) / 2;

            over.beginText();
            over.setFontAndSize(baseFont, size);
            over.setColorFill(MUTED);
            over.setTextMatrix(x, 24);
            over.showText(label);
            over.endText();

            // El total de páginas no se conoce hasta el final: se deja un hueco que se rellena al cerrar.
            over.addTemplate(totalPages, x + labelWidth, 24);
        }

        @Override
        public void onCloseDocument(PdfWriter writer, Document document) {
            totalPages.beginText();
            totalPages.setFontAndSize(baseFont, 7.5f);
            totalPages.setColorFill(MUTED);
            totalPages.setTextMatrix(0, 0);
            totalPages.showText(String.valueOf(writer.getPageNumber() - 1));
            totalPages.endText();
        }
    }
}
