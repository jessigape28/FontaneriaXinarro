package com.fontaneriaxinarro.backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;
import org.springframework.beans.factory.annotation.Autowired;

import com.fontaneriaxinarro.backend.exception.ResourceNotFoundException;
import com.fontaneriaxinarro.backend.model.dto.CompanyDTO;
import com.fontaneriaxinarro.backend.model.dto.CreateInvoiceLineRequestDTO;
import com.fontaneriaxinarro.backend.model.dto.CreateSalesInvoiceRequestDTO;
import com.fontaneriaxinarro.backend.model.dto.RegisterPaymentRequestDTO;
import com.fontaneriaxinarro.backend.model.dto.SalesInvoiceDTO;
import com.fontaneriaxinarro.backend.model.entity.Customer;
import com.fontaneriaxinarro.backend.model.entity.Item;
import com.fontaneriaxinarro.backend.model.enums.IvaType;
import com.fontaneriaxinarro.backend.model.enums.PaymentOption;
import com.fontaneriaxinarro.backend.model.enums.PaymentTerm;
import com.fontaneriaxinarro.backend.model.enums.Province;
import com.fontaneriaxinarro.backend.support.IntegrationTest;

/** El PDF de la factura de venta: qué lleva, cómo se marcan borradores y anuladas, y que los datos queden fijados. */
class InvoicePdfServiceTest extends IntegrationTest {

    private static final int YEAR = LocalDate.now().getYear();

    @Autowired
    private InvoicePdfService pdfService;

    @Autowired
    private CompanyService companyService;

    // ----------------------------------------------------------------------------------------------- ayudantes

    private void configureCompany() {
        companyService.save(new CompanyDTO("Fontanería Xinarro, S.L.", "Xinarro", "B12345674", "C/ Mayor 12", "28001",
                "Madrid", Province.MADRID, "600 123 456", "info@xinarro.es", "www.xinarro.es",
                "ES9121000418450200051332",
                "Inscrita en el Registro Mercantil de Madrid. Gracias por confiar en nosotros."));
    }

    private byte[] png() throws IOException {
        BufferedImage image = new BufferedImage(120, 60, BufferedImage.TYPE_INT_RGB);
        var graphics = image.createGraphics();
        graphics.setColor(new Color(79, 70, 229));
        graphics.fillRect(0, 0, 120, 60);
        graphics.setColor(Color.WHITE);
        graphics.drawString("XINARRO", 25, 35);
        graphics.dispose();

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);

        return out.toByteArray();
    }

    private Customer customerWithAddress() {
        Customer customer = newCustomer();
        customer.setName("Ñandú Hermanos");
        customerRepository.saveAndFlush(customer);
        addAddress(customer, "C/ Ñoño 5, 2.º B", "Alcorcón", "28920");

        return customer;
    }

    private SalesInvoiceDTO issuedWithWork(Customer customer) {
        Item item = newItem("1.00");
        SalesInvoiceDTO draft = salesInvoiceService.createDraft(new CreateSalesInvoiceRequestDTO(
                customer.getId(), PaymentTerm.NET_30, "OBRA-7", "Pago según presupuesto aceptado",
                "Sustitución de la caldera de gas.\nRevisión de la instalación y prueba de estanqueidad.",
                List.of(new CreateInvoiceLineRequestDTO(item.getId(), "Caldera de condensación 24 kW", 1,
                        new BigDecimal("100.00"), IvaType.GENERAL_21)),
                null, null));

        return salesInvoiceService.issue(draft.id());
    }

    // Texto de todo el PDF, con los espacios y saltos de línea normalizados para poder buscar frases.
    private String text(byte[] pdf) throws IOException {
        PdfReader reader = new PdfReader(pdf);
        PdfTextExtractor extractor = new PdfTextExtractor(reader);
        StringBuilder all = new StringBuilder();

        for (int page = 1; page <= reader.getNumberOfPages(); page++) {
            all.append(extractor.getTextFromPage(page)).append(' ');
        }

        reader.close();

        return all.toString().replaceAll("\\s+", " ");
    }

    private int pages(byte[] pdf) throws IOException {
        PdfReader reader = new PdfReader(pdf);
        int count = reader.getNumberOfPages();
        reader.close();

        return count;
    }

    private void keepSample(String name, byte[] pdf) throws IOException {
        Path dir = Path.of("target", "sample-pdfs");
        Files.createDirectories(dir);
        Files.write(dir.resolve(name), pdf);
    }

    // ----------------------------------------------------------------------------------------------------- tests

    @Test
    @DisplayName("la factura emitida lleva empresa, cliente, trabajo realizado, líneas, IVA, total, vencimiento y pie")
    void issuedInvoiceContainsEverything() throws IOException {
        configureCompany();
        companyService.saveLogo(png());
        SalesInvoiceDTO invoice = issuedWithWork(customerWithAddress());

        InvoicePdfService.PdfDocument pdf = pdfService.salesInvoicePdf(invoice.id());
        keepSample("factura-emitida.pdf", pdf.content());
        String text = text(pdf.content());

        assertThat(new String(pdf.content(), 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
        assertThat(pdf.fileName()).isEqualTo("F-" + YEAR + "-0001.pdf");

        // Empresa
        assertThat(text).contains("Fontanería Xinarro, S.L.", "NIF: B12345674", "C/ Mayor 12", "28001 Madrid (Madrid)",
                "Tel. 600 123 456", "info@xinarro.es", "www.xinarro.es");
        // Documento
        assertThat(text).contains("FACTURA", "Nº F-" + YEAR + "-0001", "Fecha: " + LocalDate.now().format(
                java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")));
        assertThat(text).doesNotContain("BORRADOR");
        // Destinatario (con tildes y eñes)
        assertThat(text).contains("CLIENTE", "Ñandú Hermanos", "NIF/CIF: " + invoice.billingTaxId(),
                "C/ Ñoño 5, 2.º B", "28920 Alcorcón (Madrid)");
        assertThat(text).contains("Referencia: OBRA-7", "Forma de pago: A 30 días");
        // Trabajo realizado
        assertThat(text).contains("TRABAJO REALIZADO", "Sustitución de la caldera de gas.",
                "Revisión de la instalación y prueba de estanqueidad.");
        // Líneas y totales
        assertThat(text).contains("Caldera de condensación 24 kW", "100,00 €", "21 %");
        assertThat(text).contains("Base imponible", "IVA 21 % sobre 100,00 €", "21,00 €", "TOTAL", "121,00 €");
        // Vencimiento y cuenta
        assertThat(text).contains("VENCIMIENTOS Y FORMA DE PAGO",
                LocalDate.now().plusDays(30).format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")),
                "ES91 2100 0418 4502 0005 1332");
        // Observaciones y pie
        assertThat(text).contains("OBSERVACIONES", "Pago según presupuesto aceptado");
        assertThat(text).contains("Inscrita en el Registro Mercantil de Madrid. Gracias por confiar en nosotros.");
        assertThat(text).contains("Página 1 de 1");
    }

    @Test
    @DisplayName("el logotipo, si lo hay al emitir, va dentro del PDF")
    void logoIsEmbedded() throws IOException {
        configureCompany();
        SalesInvoiceDTO without = issuedWithWork(customerWithAddress());

        companyService.saveLogo(png());
        SalesInvoiceDTO with = issuedWithWork(customerWithAddress());

        assertThat(new String(pdfService.salesInvoicePdf(without.id()).content(), StandardCharsets.ISO_8859_1))
                .doesNotContainPattern("/Subtype\s*/Image");
        assertThat(new String(pdfService.salesInvoicePdf(with.id()).content(), StandardCharsets.ISO_8859_1))
                .containsPattern("/Subtype\s*/Image");
    }

    @Test
    @DisplayName("un borrador se imprime con la marca BORRADOR y sin número, incluso sin datos de empresa")
    void draftIsMarked() throws IOException {
        Customer customer = customerWithAddress();
        SalesInvoiceDTO draft = draft(customer, line(newItem("50.00"), 2, null, IvaType.GENERAL_21));

        InvoicePdfService.PdfDocument pdf = pdfService.salesInvoicePdf(draft.id());
        keepSample("borrador.pdf", pdf.content());
        String text = text(pdf.content());

        assertThat(pdf.fileName()).isEqualTo("Borrador-" + draft.id() + ".pdf");
        assertThat(text).contains("BORRADOR", "sin número ni validez", "(Datos de la empresa sin rellenar)");
        assertThat(text).doesNotContain("Nº F-");
    }

    @Test
    @DisplayName("una factura emitida no se imprime hasta rellenar los datos de la empresa")
    void issuedNeedsCompany() {
        SalesInvoiceDTO invoice = issuedInvoice(customerWithAddress(), PaymentTerm.CASH);

        assertThatThrownBy(() -> pdfService.salesInvoicePdf(invoice.id()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Rellena los datos de la empresa");
    }

    @Test
    @DisplayName("la rectificativa sale como tal, con la factura que anula, el motivo y los importes en negativo")
    void rectification() throws IOException {
        configureCompany();
        SalesInvoiceDTO original = issuedWithWork(customerWithAddress());
        SalesInvoiceDTO rectification = salesInvoiceService.rectify(original.id(), "Cliente equivocado");

        InvoicePdfService.PdfDocument pdf = pdfService.salesInvoicePdf(rectification.id());
        keepSample("rectificativa.pdf", pdf.content());
        String text = text(pdf.content());

        assertThat(pdf.fileName()).isEqualTo("R-" + YEAR + "-0001.pdf");
        assertThat(text).contains("FACTURA RECTIFICATIVA", "Nº R-" + YEAR + "-0001",
                "Rectifica la factura " + original.number(), "Motivo: Cliente equivocado");
        assertThat(text).contains("-100,00 €", "-121,00 €");
        // No hay nada que cobrar: ni forma de pago, ni vencimientos, ni cuenta para transferir.
        assertThat(text).doesNotContain("Forma de pago: A 30 días", "VENCIMIENTOS", "Pago por transferencia");
    }

    @Test
    @DisplayName("la factura anulada lleva la marca ANULADA")
    void cancelledIsMarked() throws IOException {
        configureCompany();
        SalesInvoiceDTO original = issuedWithWork(customerWithAddress());
        salesInvoiceService.rectify(original.id(), "Error");

        String text = text(pdfService.salesInvoicePdf(original.id()).content());

        assertThat(text).contains("ANULADA", "Nº " + original.number());
    }

    @Test
    @DisplayName("el destinatario sale como se fijó al emitir, aunque el cliente cambie después")
    void recipientIsFrozen() throws IOException {
        configureCompany();
        Customer customer = customerWithAddress();
        SalesInvoiceDTO invoice = issuedWithWork(customer);

        customer.setName("Nombre Posterior");
        customer.getAddresses().get(0).setStreet("Calle Posterior 99");
        customerRepository.saveAndFlush(customer);

        String text = text(pdfService.salesInvoicePdf(invoice.id()).content());

        assertThat(text).contains("Ñandú Hermanos", "C/ Ñoño 5, 2.º B");
        assertThat(text).doesNotContain("Nombre Posterior", "Calle Posterior 99");
    }

    @Test
    @DisplayName("desglosa el IVA por tipos, incluido el exento")
    void vatBreakdown() throws IOException {
        configureCompany();
        Customer customer = customerWithAddress();
        Item item = newItem("1.00");
        SalesInvoiceDTO draft = draft(customer,
                line(item, 1, "100.00", IvaType.GENERAL_21),
                line(item, 1, "50.00", IvaType.REDUCED_10),
                line(item, 1, "20.00", IvaType.EXEMPT));
        SalesInvoiceDTO invoice = salesInvoiceService.issue(draft.id());

        String text = text(pdfService.salesInvoicePdf(invoice.id()).content());

        assertThat(text).contains("IVA 0 % (exento)", "IVA 10 % sobre 50,00 €", "5,00 €",
                "IVA 21 % sobre 100,00 €", "21,00 €", "170,00 €", "196,00 €");
    }

    @Test
    @DisplayName("los vencimientos ya pagados salen marcados como pagados")
    void paidDueDates() throws IOException {
        configureCompany();
        SalesInvoiceDTO invoice = issuedWithWork(customerWithAddress());
        salesInvoiceService.registerPayment(invoice.id(), invoice.payments().get(0).id(),
                new RegisterPaymentRequestDTO(new BigDecimal("40.00"), null, PaymentOption.TRANSFER));

        String text = text(pdfService.salesInvoicePdf(invoice.id()).content());

        assertThat(text).contains("40,00 € (pagado el", "transferencia)", "81,00 €");
    }

    @Test
    @DisplayName("una factura larga sigue en más páginas, con numeración y cabecera de la tabla repetida")
    void multiplePages() throws IOException {
        configureCompany();
        Customer customer = customerWithAddress();
        Item item = newItem("1.00");

        List<CreateInvoiceLineRequestDTO> lines = new ArrayList<>();
        for (int i = 1; i <= 70; i++) {
            lines.add(new CreateInvoiceLineRequestDTO(item.getId(), "Línea de prueba número " + i, 1,
                    new BigDecimal("10.00"), IvaType.GENERAL_21));
        }
        SalesInvoiceDTO invoice = salesInvoiceService.issue(salesInvoiceService.createDraft(
                new CreateSalesInvoiceRequestDTO(customer.getId(), PaymentTerm.CASH, null, null, null, lines, null,
                        null)).id());

        byte[] pdf = pdfService.salesInvoicePdf(invoice.id()).content();
        keepSample("factura-larga.pdf", pdf);
        int pageCount = pages(pdf);
        String text = text(pdf);

        assertThat(pageCount).isGreaterThanOrEqualTo(2);
        assertThat(text).contains("Página 1 de " + pageCount, "Página " + pageCount + " de " + pageCount);
        // El extractor de texto pega las celdas de una fila, por eso no se busca un espacio detrás del número.
        assertThat(text).contains("Línea de prueba número 1", "Línea de prueba número 70");
        // El total sale una sola vez, al final.
        assertThat(text).contains("TOTAL", "847,00 €");
    }

    @Test
    @DisplayName("una factura que no existe da no encontrada")
    void unknownInvoice() {
        assertThatThrownBy(() -> pdfService.salesInvoicePdf(-1L)).isInstanceOf(ResourceNotFoundException.class);
    }
}
