package com.fontaneriaxinarro.backend.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.fontaneriaxinarro.backend.model.dto.CreateInvoiceLineRequestDTO;
import com.fontaneriaxinarro.backend.model.dto.CreatePurchaseInvoiceRequestDTO;
import com.fontaneriaxinarro.backend.model.dto.DashboardDTO;
import com.fontaneriaxinarro.backend.model.dto.PurchaseInvoiceDTO;
import com.fontaneriaxinarro.backend.model.dto.RegisterPaymentRequestDTO;
import com.fontaneriaxinarro.backend.model.dto.SalesInvoiceDTO;
import com.fontaneriaxinarro.backend.model.entity.Customer;
import com.fontaneriaxinarro.backend.model.entity.SalesInvoice;
import com.fontaneriaxinarro.backend.model.entity.Supplier;
import com.fontaneriaxinarro.backend.model.enums.IvaType;
import com.fontaneriaxinarro.backend.model.enums.PaymentOption;
import com.fontaneriaxinarro.backend.model.enums.PaymentTerm;
import com.fontaneriaxinarro.backend.repository.ISalesInvoiceRepository;
import com.fontaneriaxinarro.backend.support.IntegrationTest;

/**
 * Resumen general. Los tests miran diferencias respecto a lo que ya hubiera en la base, así que no dependen
 * de que esté vacía.
 */
class DashboardServiceTest extends IntegrationTest {

    @Autowired
    private DashboardService dashboardService;

    @Autowired
    private PurchaseInvoiceService purchaseInvoiceService;

    @Autowired
    private ISalesInvoiceRepository salesInvoiceRepository;

    private PurchaseInvoiceDTO purchase(Supplier supplier, String number, int daysAgo, PaymentTerm term) {
        return purchaseInvoiceService.createPurchaseInvoice(new CreatePurchaseInvoiceRequestDTO(
                supplier.getId(), number, LocalDate.now().minusDays(daysAgo), term, null,
                List.of(new CreateInvoiceLineRequestDTO(null, "Material", 1, new BigDecimal("100.00"),
                        IvaType.GENERAL_21)),
                null));
    }

    @Test
    @DisplayName("suma lo pendiente de cobro de las facturas de venta emitidas")
    void salesPending() {
        DashboardDTO before = dashboardService.summary();
        Customer customer = newCustomer();
        SalesInvoiceDTO first = issuedInvoice(customer, PaymentTerm.NET_30);   // 121 €
        issuedInvoice(customer, PaymentTerm.NET_30);                           // 121 €
        salesInvoiceService.registerPayment(first.id(), first.payments().get(0).id(),
                new RegisterPaymentRequestDTO(new BigDecimal("21.00"), null, PaymentOption.CASH));

        DashboardDTO after = dashboardService.summary();

        assertThat(after.sales().pendingCount() - before.sales().pendingCount()).isEqualTo(2);
        assertThat(after.sales().pendingAmount().subtract(before.sales().pendingAmount()))
                .isEqualByComparingTo("221.00");
    }

    @Test
    @DisplayName("las facturas pagadas, anuladas y los borradores no cuentan como pendientes")
    void excludesPaidCancelledAndDrafts() {
        DashboardDTO before = dashboardService.summary();
        Customer customer = newCustomer();
        SalesInvoiceDTO paid = issuedInvoice(customer, PaymentTerm.NET_30);
        salesInvoiceService.registerPayment(paid.id(), paid.payments().get(0).id(),
                new RegisterPaymentRequestDTO(new BigDecimal("121.00"), null, PaymentOption.CASH));
        SalesInvoiceDTO cancelled = issuedInvoice(customer, PaymentTerm.NET_30);
        salesInvoiceService.rectify(cancelled.id(), "Error");
        draft(customer, line(newItem("5.00"), 1, null, IvaType.EXEMPT));

        DashboardDTO after = dashboardService.summary();

        assertThat(after.sales().pendingCount()).isEqualTo(before.sales().pendingCount());
        assertThat(after.sales().pendingAmount()).isEqualByComparingTo(before.sales().pendingAmount());
    }

    @Test
    @DisplayName("una factura de venta con plazo recién emitida no está vencida y una al contado nunca lo está")
    void freshAndCashAreNotOverdue() {
        DashboardDTO before = dashboardService.summary();
        Customer customer = newCustomer();
        issuedInvoice(customer, PaymentTerm.NET_30);
        issuedInvoice(customer, PaymentTerm.CASH);

        DashboardDTO after = dashboardService.summary();

        assertThat(after.sales().overdueCount()).isEqualTo(before.sales().overdueCount());
        assertThat(after.sales().overdueAmount()).isEqualByComparingTo(before.sales().overdueAmount());
    }

    @Test
    @DisplayName("una factura de compra con vencimiento pasado cuenta como vencida, con su importe y su lugar en la lista")
    void purchaseOverdue() {
        DashboardDTO before = dashboardService.summary();
        Supplier supplier = newSupplier();
        // Fecha de hace 60 días con plazo de 30: venció hace 30 días.
        PurchaseInvoiceDTO late = purchase(supplier, "LATE-1", 60, PaymentTerm.NET_30);
        // Fecha de hoy con plazo de 30: vence dentro de un mes.
        purchase(supplier, "OK-1", 0, PaymentTerm.NET_30);

        DashboardDTO after = dashboardService.summary();

        assertThat(after.purchases().pendingCount() - before.purchases().pendingCount()).isEqualTo(2);
        assertThat(after.purchases().overdueCount() - before.purchases().overdueCount()).isEqualTo(1);
        assertThat(after.purchases().overdueAmount().subtract(before.purchases().overdueAmount()))
                .isEqualByComparingTo("121.00");
        assertThat(after.purchases().topOverdue())
                .filteredOn(item -> item.invoiceId().equals(late.id()))
                .singleElement()
                .satisfies(item -> {
                    assertThat(item.number()).isEqualTo("LATE-1");
                    assertThat(item.partyName()).isEqualTo(supplier.getName());
                    assertThat(item.dueDate()).isEqualTo(LocalDate.now().minusDays(30));
                });
    }

    @Test
    @DisplayName("al pagar una factura vencida deja de estar vencida")
    void payingClearsOverdue() {
        Supplier supplier = newSupplier();
        PurchaseInvoiceDTO late = purchase(supplier, "LATE-2", 90, PaymentTerm.NET_30);
        DashboardDTO withOverdue = dashboardService.summary();

        purchaseInvoiceService.registerPayment(late.id(), late.payments().get(0).id(),
                new RegisterPaymentRequestDTO(new BigDecimal("121.00"), null, PaymentOption.TRANSFER));
        DashboardDTO afterPaying = dashboardService.summary();

        assertThat(withOverdue.purchases().overdueCount() - afterPaying.purchases().overdueCount()).isEqualTo(1);
        assertThat(afterPaying.purchases().topOverdue()).noneMatch(item -> item.invoiceId().equals(late.id()));
    }

    @Test
    @DisplayName("los vencidos se listan del más antiguo al más reciente, con un máximo de cinco")
    void topOverdueIsOrderedAndLimited() {
        Supplier supplier = newSupplier();
        for (int i = 0; i < 7; i++) {
            purchase(supplier, "O-" + i, 40 + i * 10, PaymentTerm.NET_30);
        }

        List<DashboardDTO.Overdue> top = dashboardService.summary().purchases().topOverdue();

        assertThat(top).hasSizeLessThanOrEqualTo(5);
        assertThat(top).extracting(DashboardDTO.Overdue::dueDate).isSorted();
    }

    @Test
    @DisplayName("cuenta los borradores con más de 15 días sin emitir, y no los más recientes")
    void staleDrafts() {
        long before = dashboardService.summary().staleDrafts();
        Customer customer = newCustomer();
        SalesInvoiceDTO fresh = draft(customer, line(newItem("5.00"), 1, null, IvaType.EXEMPT));
        SalesInvoiceDTO old = draft(customer, line(newItem("5.00"), 1, null, IvaType.EXEMPT));
        SalesInvoiceDTO borderline = draft(customer, line(newItem("5.00"), 1, null, IvaType.EXEMPT));

        setCreatedAt(old.id(), LocalDate.now().minusDays(20));
        setCreatedAt(borderline.id(), LocalDate.now().minusDays(15));   // 15 días justos: todavía en plazo

        assertThat(fresh.id()).isNotNull();
        assertThat(dashboardService.summary().staleDrafts() - before).isEqualTo(1);
    }

    private void setCreatedAt(Long invoiceId, LocalDate date) {
        SalesInvoice invoice = salesInvoiceRepository.findById(invoiceId).orElseThrow();
        invoice.setCreatedAt(date);
        salesInvoiceRepository.saveAndFlush(invoice);
    }
}
