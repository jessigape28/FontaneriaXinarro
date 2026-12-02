package com.fontaneriaxinarro.backend.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;
import org.springframework.beans.factory.annotation.Autowired;

import com.fontaneriaxinarro.backend.model.dto.CompanyDTO;
import com.fontaneriaxinarro.backend.model.dto.SalesInvoiceDTO;
import com.fontaneriaxinarro.backend.model.entity.Customer;
import com.fontaneriaxinarro.backend.model.enums.IvaType;
import com.fontaneriaxinarro.backend.model.enums.PaymentTerm;
import com.fontaneriaxinarro.backend.repository.IIssuerSnapshotRepository;
import com.fontaneriaxinarro.backend.repository.ISalesInvoiceRepository;
import com.fontaneriaxinarro.backend.support.IntegrationTest;

/** Los datos de la empresa se fijan al emitir: cambiar la ficha solo afecta a las facturas posteriores. */
class IssuerFreezeTest extends IntegrationTest {

    private static final String OLD_IBAN = "ES91 2100 0418 4502 0005 1332";
    private static final String NEW_IBAN = "GB82 WEST 1234 5698 7654 32";

    @Autowired
    private CompanyService companyService;

    @Autowired
    private InvoicePdfService pdfService;

    @Autowired
    private IIssuerSnapshotRepository snapshotRepository;

    @Autowired
    private ISalesInvoiceRepository salesInvoiceRepository;

    private void company(String legalName, String address, String iban, String footer) {
        companyService.save(new CompanyDTO(legalName, null, "B12345674", address, "28001", "Madrid", null, null,
                null, null, iban, footer));
    }

    private void oldCompany() {
        company("Empresa Antigua S.L.", "C/ Vieja 1", OLD_IBAN, "Pie antiguo");
    }

    private void newCompany() {
        company("Empresa Nueva S.L.", "C/ Nueva 2", NEW_IBAN, "Pie nuevo");
    }

    private byte[] png() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(30, 20, BufferedImage.TYPE_INT_RGB), "png", out);

        return out.toByteArray();
    }

    private byte[] pdf(SalesInvoiceDTO invoice) {
        return pdfService.salesInvoicePdf(invoice.id()).content();
    }

    private String text(SalesInvoiceDTO invoice) throws IOException {
        PdfReader reader = new PdfReader(pdf(invoice));
        String text = new PdfTextExtractor(reader).getTextFromPage(1).replaceAll("\\s+", " ");
        reader.close();

        return text;
    }

    private boolean hasImage(SalesInvoiceDTO invoice) {
        return new String(pdf(invoice), StandardCharsets.ISO_8859_1).matches("(?s).*/Subtype\\s*/Image.*");
    }

    private SalesInvoiceDTO issue() {
        return issuedInvoice(newCustomer(), PaymentTerm.NET_30);
    }

    @Test
    @DisplayName("una factura emitida conserva nombre, dirección, IBAN y pie aunque la empresa cambie")
    void issuedInvoiceKeepsOldData() throws IOException {
        oldCompany();
        SalesInvoiceDTO before = issue();

        newCompany();
        SalesInvoiceDTO after = issue();

        assertThat(text(before)).contains("Empresa Antigua S.L.", "C/ Vieja 1", OLD_IBAN, "Pie antiguo")
                .doesNotContain("Empresa Nueva", NEW_IBAN, "Pie nuevo");
        assertThat(text(after)).contains("Empresa Nueva S.L.", "C/ Nueva 2", NEW_IBAN, "Pie nuevo")
                .doesNotContain("Empresa Antigua", OLD_IBAN);
    }

    @Test
    @DisplayName("añadir el IBAN después no lo pone en las facturas ya emitidas")
    void addingIbanLaterDoesNotReachOldInvoices() throws IOException {
        company("Empresa S.L.", "C/ Uno 1", null, null);
        SalesInvoiceDTO before = issue();

        company("Empresa S.L.", "C/ Uno 1", OLD_IBAN, null);
        SalesInvoiceDTO after = issue();

        assertThat(text(before)).doesNotContain("Pago por transferencia");
        assertThat(text(after)).contains("Pago por transferencia a: " + OLD_IBAN);
    }

    @Test
    @DisplayName("el logotipo también se fija: quitarlo o ponerlo no cambia las facturas emitidas")
    void logoIsFrozen() throws IOException {
        oldCompany();
        SalesInvoiceDTO withoutLogo = issue();

        companyService.saveLogo(png());
        SalesInvoiceDTO withLogo = issue();

        companyService.deleteLogo();
        SalesInvoiceDTO afterDelete = issue();

        assertThat(hasImage(withoutLogo)).isFalse();
        assertThat(hasImage(withLogo)).isTrue();
        assertThat(hasImage(afterDelete)).isFalse();
    }

    @Test
    @DisplayName("los borradores muestran siempre los datos actuales, y al emitirse quedan fijados")
    void draftsFollowCurrentData() throws IOException {
        oldCompany();
        Customer customer = newCustomer();
        SalesInvoiceDTO draft = draft(customer, line(newItem("10.00"), 1, null, IvaType.GENERAL_21));

        newCompany();
        assertThat(text(draft)).contains("Empresa Nueva S.L.");

        SalesInvoiceDTO issued = salesInvoiceService.issue(draft.id());
        oldCompany();

        assertThat(text(issued)).contains("Empresa Nueva S.L.").doesNotContain("Empresa Antigua");
    }

    @Test
    @DisplayName("las facturas con los mismos datos comparten la copia; solo se crea otra si algo cambia")
    void snapshotsAreShared() {
        oldCompany();
        issue();
        issue();
        assertThat(snapshotRepository.count()).isEqualTo(1);

        oldCompany();   // guardar sin cambiar nada
        issue();
        assertThat(snapshotRepository.count()).isEqualTo(1);

        newCompany();
        issue();
        assertThat(snapshotRepository.count()).isEqualTo(2);
    }

    @Test
    @DisplayName("una factura emitida antes de esta función se fija con los datos de antes del siguiente cambio")
    void legacyInvoicesAreFrozenBeforeTheChange() throws IOException {
        oldCompany();
        SalesInvoiceDTO legacy = issue();
        // Como quedó una factura anterior a la función: sin datos de empresa fijados.
        salesInvoiceRepository.findById(legacy.id()).orElseThrow().setIssuer(null);
        salesInvoiceRepository.flush();

        newCompany();

        assertThat(text(legacy)).contains("Empresa Antigua S.L.", OLD_IBAN).doesNotContain("Empresa Nueva");
    }

    @Test
    @DisplayName("una emitida antes de configurar la empresa toma la primera configuración y la conserva")
    void issuedBeforeConfiguring() throws IOException {
        SalesInvoiceDTO early = issue();

        oldCompany();
        assertThat(text(early)).contains("Empresa Antigua S.L.");

        newCompany();
        assertThat(text(early)).contains("Empresa Antigua S.L.").doesNotContain("Empresa Nueva");
    }

    @Test
    @DisplayName("la rectificativa lleva los datos actuales; la original anulada conserva los suyos")
    void rectificationUsesCurrentData() throws IOException {
        oldCompany();
        SalesInvoiceDTO original = issue();

        newCompany();
        SalesInvoiceDTO rectification = salesInvoiceService.rectify(original.id(), "Error");

        assertThat(text(rectification)).contains("Empresa Nueva S.L.").doesNotContain("Empresa Antigua");
        assertThat(text(original)).contains("Empresa Antigua S.L.").doesNotContain("Empresa Nueva");
    }

    @Test
    @DisplayName("un cambio rechazado no fija ni altera nada")
    void rejectedChangeDoesNothing() throws IOException {
        oldCompany();
        SalesInvoiceDTO invoice = issue();

        org.assertj.core.api.Assertions
                .assertThatThrownBy(() -> company("  ", "C/ X", null, null))
                .isInstanceOf(IllegalArgumentException.class);

        assertThat(text(invoice)).contains("Empresa Antigua S.L.");
        assertThat(snapshotRepository.count()).isEqualTo(1);
    }
}
