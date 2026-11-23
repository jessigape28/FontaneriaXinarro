package com.fontaneriaxinarro.backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.fontaneriaxinarro.backend.model.dto.CreateInvoiceLineRequestDTO;
import com.fontaneriaxinarro.backend.model.dto.CreatePurchaseInvoiceRequestDTO;
import com.fontaneriaxinarro.backend.model.dto.PurchaseInvoiceDTO;
import com.fontaneriaxinarro.backend.model.dto.PurchaseInvoiceReportDTO;
import com.fontaneriaxinarro.backend.model.dto.PurchasePaymentReportDTO;
import com.fontaneriaxinarro.backend.model.dto.RegisterPaymentRequestDTO;
import com.fontaneriaxinarro.backend.model.dto.SalesInvoiceDTO;
import com.fontaneriaxinarro.backend.model.dto.SalesInvoiceReportDTO;
import com.fontaneriaxinarro.backend.model.dto.SalesPaymentReportDTO;
import com.fontaneriaxinarro.backend.model.dto.VatBreakdownDTO;
import com.fontaneriaxinarro.backend.model.entity.Customer;
import com.fontaneriaxinarro.backend.model.entity.Item;
import com.fontaneriaxinarro.backend.model.entity.Supplier;
import com.fontaneriaxinarro.backend.model.enums.InvoiceStatus;
import com.fontaneriaxinarro.backend.model.enums.IvaType;
import com.fontaneriaxinarro.backend.model.enums.PaymentOption;
import com.fontaneriaxinarro.backend.model.enums.PaymentTerm;
import com.fontaneriaxinarro.backend.support.IntegrationTest;

/** Listados para los trimestres: filtros, totales, desglose de IVA y qué pagos cuentan. */
class ReportServiceTest extends IntegrationTest {

    private static final LocalDate TODAY = LocalDate.now();

    @Autowired
    private SalesReportService salesReportService;

    @Autowired
    private PurchaseReportService purchaseReportService;

    @Autowired
    private PurchaseInvoiceService purchaseInvoiceService;

    private RegisterPaymentRequestDTO payment(String amount) {
        return new RegisterPaymentRequestDTO(new BigDecimal(amount), null, PaymentOption.TRANSFER);
    }

    private BigDecimal vatOf(List<VatBreakdownDTO> breakdown, IvaType type) {
        return breakdown.stream().filter(item -> item.ivaType() == type).findFirst().orElseThrow().vat();
    }

    private BigDecimal baseOf(List<VatBreakdownDTO> breakdown, IvaType type) {
        return breakdown.stream().filter(item -> item.ivaType() == type).findFirst().orElseThrow().base();
    }

    @Nested
    @DisplayName("Listado de facturas de venta")
    class SalesInvoices {

        @Test
        @DisplayName("no incluye borradores y suma base, IVA y total de las emitidas")
        void excludesDraftsAndSums() {
            Customer customer = newCustomer();
            Item item = newItem("1.00");
            issuedInvoice(customer, PaymentTerm.CASH);   // 100 + 21 = 121
            issuedInvoice(customer, PaymentTerm.CASH);   // 100 + 21 = 121
            draft(customer, line(item, 1, "999.00", IvaType.GENERAL_21));

            SalesInvoiceReportDTO report = salesReportService.invoices(null, null, customer.getId());

            assertThat(report.rows()).hasSize(2);
            assertThat(report.rows()).allMatch(row -> row.number() != null);
            assertThat(report.totalSubtotal()).isEqualByComparingTo("200.00");
            assertThat(report.totalIva()).isEqualByComparingTo("42.00");
            assertThat(report.total()).isEqualByComparingTo("242.00");
            assertThat(report.totalPending()).isEqualByComparingTo("242.00");
            assertThat(report.totalPaid()).isEqualByComparingTo("0.00");
        }

        @Test
        @DisplayName("filtra por fechas de emisión (ambas incluidas) y por cliente")
        void filters() {
            Customer customer = newCustomer();
            Customer other = newCustomer();
            issuedInvoice(customer, PaymentTerm.CASH);
            issuedInvoice(other, PaymentTerm.CASH);

            assertThat(salesReportService.invoices(TODAY, TODAY, customer.getId()).rows()).hasSize(1);
            assertThat(salesReportService.invoices(TODAY.plusDays(1), null, customer.getId()).rows()).isEmpty();
            assertThat(salesReportService.invoices(null, TODAY.minusDays(1), customer.getId()).rows()).isEmpty();
            assertThat(salesReportService.invoices(TODAY.minusDays(5), TODAY.plusDays(5), null).rows())
                    .extracting(SalesInvoiceReportDTO.Row::customerName)
                    .contains(customer.getName(), other.getName());
        }

        @Test
        @DisplayName("una fecha inicial posterior a la final es un error")
        void invalidRange() {
            assertThatThrownBy(() -> salesReportService.invoices(TODAY, TODAY.minusDays(1), null))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("la factura rectificada y su rectificativa se compensan: los totales quedan a cero")
        void rectificationNetsToZero() {
            Customer customer = newCustomer();
            SalesInvoiceDTO original = issuedInvoice(customer, PaymentTerm.CASH);
            SalesInvoiceDTO rectification = salesInvoiceService.rectify(original.id(), "Error");

            SalesInvoiceReportDTO report = salesReportService.invoices(null, null, customer.getId());

            assertThat(report.rows()).hasSize(2);
            assertThat(report.rows()).extracting(SalesInvoiceReportDTO.Row::status)
                    .containsExactlyInAnyOrder(InvoiceStatus.CANCELLED, InvoiceStatus.PAID);
            assertThat(report.rows()).filteredOn(row -> row.id().equals(rectification.id()))
                    .singleElement()
                    .satisfies(row -> assertThat(row.rectifiedInvoiceNumber()).isEqualTo(original.number()));
            assertThat(report.totalSubtotal()).isEqualByComparingTo("0.00");
            assertThat(report.totalIva()).isEqualByComparingTo("0.00");
            assertThat(report.total()).isEqualByComparingTo("0.00");
            // De la anulada no queda nada pendiente de cobro.
            assertThat(report.totalPending()).isEqualByComparingTo("0.00");
            assertThat(report.vatBreakdown()).hasSize(1);
            assertThat(vatOf(report.vatBreakdown(), IvaType.GENERAL_21)).isEqualByComparingTo("0.00");
            assertThat(baseOf(report.vatBreakdown(), IvaType.GENERAL_21)).isEqualByComparingTo("0.00");
        }

        @Test
        @DisplayName("el desglose de IVA por tipo suma exactamente el IVA total del listado")
        void vatBreakdownMatchesTotals() {
            Customer customer = newCustomer();
            Item item = newItem("1.00");
            salesInvoiceService.issue(draft(customer,
                    line(item, 3, "3.33", IvaType.GENERAL_21),
                    line(item, 1, "50.00", IvaType.REDUCED_10),
                    line(item, 1, "20.00", IvaType.EXEMPT)).id());
            salesInvoiceService.issue(draft(customer,
                    line(item, 1, "0.50", IvaType.GENERAL_21),
                    line(item, 1, "0.50", IvaType.GENERAL_21)).id());

            SalesInvoiceReportDTO report = salesReportService.invoices(null, null, customer.getId());
            List<VatBreakdownDTO> breakdown = report.vatBreakdown();

            assertThat(breakdown).extracting(VatBreakdownDTO::ivaType)
                    .containsExactly(IvaType.EXEMPT, IvaType.REDUCED_10, IvaType.GENERAL_21);
            // 21 %: base 9,99 + 1,00 = 10,99; cuota 2,10 + 0,11 + 0,11 = 2,32
            assertThat(baseOf(breakdown, IvaType.GENERAL_21)).isEqualByComparingTo("10.99");
            assertThat(vatOf(breakdown, IvaType.GENERAL_21)).isEqualByComparingTo("2.32");
            assertThat(vatOf(breakdown, IvaType.REDUCED_10)).isEqualByComparingTo("5.00");

            BigDecimal vatSum = breakdown.stream().map(VatBreakdownDTO::vat).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal baseSum = breakdown.stream().map(VatBreakdownDTO::base).reduce(BigDecimal.ZERO, BigDecimal::add);
            assertThat(vatSum).isEqualByComparingTo(report.totalIva());
            assertThat(baseSum).isEqualByComparingTo(report.totalSubtotal());
        }
    }

    @Nested
    @DisplayName("Listado de pagos de venta")
    class SalesPayments {

        @Test
        @DisplayName("lista cobrados y pendientes, con totales, y filtra por estado y por factura")
        void paidAndPendingFilters() {
            Customer customer = newCustomer();
            SalesInvoiceDTO invoice = issuedInvoice(customer, PaymentTerm.NET_30);   // 121 €
            salesInvoiceService.registerPayment(invoice.id(), invoice.payments().get(0).id(), payment("40.00"));
            SalesInvoiceDTO other = issuedInvoice(customer, PaymentTerm.NET_30);

            SalesPaymentReportDTO all = salesReportService.payments(null, null, customer.getId(), null, null);
            assertThat(all.rows()).hasSize(3);
            assertThat(all.totalPaid()).isEqualByComparingTo("40.00");
            assertThat(all.totalPending()).isEqualByComparingTo("202.00");

            SalesPaymentReportDTO onlyPaid = salesReportService.payments(null, null, customer.getId(), null, true);
            assertThat(onlyPaid.rows()).hasSize(1);
            assertThat(onlyPaid.rows().get(0).method()).isEqualTo(PaymentOption.TRANSFER);

            SalesPaymentReportDTO onlyPending = salesReportService.payments(null, null, customer.getId(), null, false);
            assertThat(onlyPending.rows()).hasSize(2);

            SalesPaymentReportDTO byInvoice = salesReportService.payments(null, null, null, other.id(), null);
            assertThat(byInvoice.rows()).hasSize(1);
            assertThat(byInvoice.rows().get(0).invoiceNumber()).isEqualTo(other.number());
        }

        @Test
        @DisplayName("de una factura anulada solo quedan los cobros ya hechos, no los vencimientos pendientes")
        void cancelledInvoiceKeepsOnlyPaid() {
            Customer customer = newCustomer();
            SalesInvoiceDTO invoice = issuedInvoice(customer, PaymentTerm.NET_30);
            salesInvoiceService.registerPayment(invoice.id(), invoice.payments().get(0).id(), payment("21.00"));
            salesInvoiceService.rectify(invoice.id(), "Error");

            SalesPaymentReportDTO report = salesReportService.payments(null, null, customer.getId(), null, null);

            assertThat(report.rows()).hasSize(1);
            assertThat(report.rows().get(0).paid()).isTrue();
            assertThat(report.rows().get(0).invoiceStatus()).isEqualTo(InvoiceStatus.CANCELLED);
            assertThat(report.totalPaid()).isEqualByComparingTo("21.00");
            assertThat(report.totalPending()).isEqualByComparingTo("0.00");
        }
    }

    @Nested
    @DisplayName("Listados de compras")
    class Purchases {

        private PurchaseInvoiceDTO purchase(Supplier supplier, String number, LocalDate date, String unitPrice,
                IvaType iva) {
            return purchaseInvoiceService.createPurchaseInvoice(new CreatePurchaseInvoiceRequestDTO(
                    supplier.getId(), number, date, PaymentTerm.NET_30, null,
                    List.of(new CreateInvoiceLineRequestDTO(null, "Material", 1, new BigDecimal(unitPrice), iva)),
                    null));
        }

        @Test
        @DisplayName("filtra por fecha de factura y proveedor, y suma base, IVA soportado y total")
        void invoicesFilterAndTotals() {
            Supplier supplier = newSupplier();
            Supplier other = newSupplier();
            purchase(supplier, "A-1", TODAY.minusDays(40), "100.00", IvaType.GENERAL_21);
            purchase(supplier, "A-2", TODAY.minusDays(5), "50.00", IvaType.REDUCED_10);
            purchase(other, "B-1", TODAY.minusDays(5), "10.00", IvaType.GENERAL_21);

            PurchaseInvoiceReportDTO all = purchaseReportService.invoices(null, null, supplier.getId());
            assertThat(all.rows()).extracting(PurchaseInvoiceReportDTO.Row::number).containsExactly("A-1", "A-2");
            assertThat(all.totalSubtotal()).isEqualByComparingTo("150.00");
            assertThat(all.totalIva()).isEqualByComparingTo("26.00");
            assertThat(all.total()).isEqualByComparingTo("176.00");

            PurchaseInvoiceReportDTO recent = purchaseReportService.invoices(TODAY.minusDays(10), TODAY, supplier.getId());
            assertThat(recent.rows()).extracting(PurchaseInvoiceReportDTO.Row::number).containsExactly("A-2");

            assertThat(purchaseReportService.invoices(TODAY.minusDays(10), TODAY, null).rows())
                    .extracting(PurchaseInvoiceReportDTO.Row::number).contains("A-2", "B-1");
        }

        @Test
        @DisplayName("el desglose de IVA soportado suma el IVA total")
        void vatBreakdown() {
            Supplier supplier = newSupplier();
            purchase(supplier, "V-1", TODAY.minusDays(3), "100.00", IvaType.GENERAL_21);
            purchase(supplier, "V-2", TODAY.minusDays(2), "50.00", IvaType.REDUCED_10);
            purchase(supplier, "V-3", TODAY.minusDays(1), "30.00", IvaType.EXEMPT);

            PurchaseInvoiceReportDTO report = purchaseReportService.invoices(null, null, supplier.getId());

            assertThat(baseOf(report.vatBreakdown(), IvaType.GENERAL_21)).isEqualByComparingTo("100.00");
            assertThat(vatOf(report.vatBreakdown(), IvaType.GENERAL_21)).isEqualByComparingTo("21.00");
            assertThat(vatOf(report.vatBreakdown(), IvaType.REDUCED_10)).isEqualByComparingTo("5.00");
            assertThat(vatOf(report.vatBreakdown(), IvaType.EXEMPT)).isEqualByComparingTo("0.00");
            BigDecimal vatSum = report.vatBreakdown().stream().map(VatBreakdownDTO::vat)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            assertThat(vatSum).isEqualByComparingTo(report.totalIva());
        }

        @Test
        @DisplayName("el listado de pagos separa pagados y pendientes y filtra por factura")
        void paymentsReport() {
            Supplier supplier = newSupplier();
            PurchaseInvoiceDTO first = purchase(supplier, "P-1", TODAY.minusDays(3), "100.00", IvaType.GENERAL_21);
            purchase(supplier, "P-2", TODAY.minusDays(2), "100.00", IvaType.GENERAL_21);
            purchaseInvoiceService.registerPayment(first.id(), first.payments().get(0).id(), payment("121.00"));

            PurchasePaymentReportDTO all = purchaseReportService.payments(null, null, supplier.getId(), null, null);
            assertThat(all.rows()).hasSize(2);
            assertThat(all.totalPaid()).isEqualByComparingTo("121.00");
            assertThat(all.totalPending()).isEqualByComparingTo("121.00");

            assertThat(purchaseReportService.payments(null, null, supplier.getId(), null, false).rows())
                    .extracting(PurchasePaymentReportDTO.Row::invoiceNumber).containsExactly("P-2");
            assertThat(purchaseReportService.payments(null, null, null, first.id(), null).rows())
                    .extracting(PurchasePaymentReportDTO.Row::paid).containsExactly(true);
        }
    }
}
