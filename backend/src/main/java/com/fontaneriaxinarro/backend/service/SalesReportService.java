package com.fontaneriaxinarro.backend.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fontaneriaxinarro.backend.model.dto.SalesInvoiceReportDTO;
import com.fontaneriaxinarro.backend.model.dto.SalesPaymentReportDTO;
import com.fontaneriaxinarro.backend.model.entity.Customer;
import com.fontaneriaxinarro.backend.model.entity.SalesInvoice;
import com.fontaneriaxinarro.backend.model.entity.SalesInvoicePayment;
import com.fontaneriaxinarro.backend.model.enums.InvoiceStatus;
import com.fontaneriaxinarro.backend.repository.ISalesInvoiceRepository;

/**
 * Listados de facturas y de pagos de venta para los periodos fiscales (trimestres, años...).
 * Siempre sobre facturas emitidas: los borradores no tienen número ni fecha de emisión y no se incluyen.
 * Las anuladas y las rectificativas sí, para que los totales cuadren (la rectificativa va en negativo).
 */
@Service
@Transactional(readOnly = true)
public class SalesReportService {

    private final ISalesInvoiceRepository salesInvoiceRepository;

    public SalesReportService(ISalesInvoiceRepository salesInvoiceRepository) {
        this.salesInvoiceRepository = salesInvoiceRepository;
    }

    public SalesInvoiceReportDTO invoices(LocalDate from, LocalDate to, Long customerId) {
        List<SalesInvoice> invoices = filterInvoices(from, to, customerId, null);
        List<SalesInvoiceReportDTO.Row> rows = invoices.stream()
                .map(this::toInvoiceRow)
                .toList();

        VatBreakdownBuilder breakdown = new VatBreakdownBuilder();
        invoices.forEach(invoice -> invoice.getLines()
                .forEach(line -> breakdown.add(line.getIvaType(), line.getSubtotal())));

        return new SalesInvoiceReportDTO(
                rows,
                sum(rows, SalesInvoiceReportDTO.Row::subtotal),
                sum(rows, SalesInvoiceReportDTO.Row::ivaAmount),
                sum(rows, SalesInvoiceReportDTO.Row::total),
                sum(rows, SalesInvoiceReportDTO.Row::paidAmount),
                sum(rows, SalesInvoiceReportDTO.Row::pendingAmount),
                breakdown.build());
    }

    /**
     * Vencimientos de las facturas que cumplen el filtro. paid: true = solo cobrados, false = solo
     * pendientes, null = todos. Los vencimientos pendientes de una factura anulada no se listan: ya no
     * hay nada que cobrar. Los ya cobrados sí, porque el dinero se recibió.
     */
    public SalesPaymentReportDTO payments(LocalDate from, LocalDate to, Long customerId, Long invoiceId,
            Boolean paid) {
        List<SalesPaymentReportDTO.Row> rows = filterInvoices(from, to, customerId, invoiceId).stream()
                .flatMap(invoice -> invoice.getPayments().stream()
                        .filter(payment -> paid == null || payment.isPaid() == paid)
                        .filter(payment -> payment.isPaid() || invoice.getStatus() != InvoiceStatus.CANCELLED)
                        .sorted(Comparator.comparing(SalesInvoicePayment::getDueDate)
                                .thenComparing(SalesInvoicePayment::getId))
                        .map(payment -> toPaymentRow(invoice, payment)))
                .toList();

        return new SalesPaymentReportDTO(
                rows,
                sumPayments(rows, true),
                sumPayments(rows, false));
    }

    // Facturas emitidas (no borradores) del periodo, por fecha de emisión, de más antigua a más reciente.
    private List<SalesInvoice> filterInvoices(LocalDate from, LocalDate to, Long customerId, Long invoiceId) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new IllegalArgumentException("La fecha inicial no puede ser posterior a la final");
        }

        return salesInvoiceRepository.findByStatusNot(InvoiceStatus.DRAFT).stream()
                .filter(invoice -> invoice.getIssueDate() != null)
                .filter(invoice -> from == null || !invoice.getIssueDate().isBefore(from))
                .filter(invoice -> to == null || !invoice.getIssueDate().isAfter(to))
                .filter(invoice -> customerId == null || invoice.getCustomer().getId().equals(customerId))
                .filter(invoice -> invoiceId == null || invoice.getId().equals(invoiceId))
                .sorted(Comparator.comparing(SalesInvoice::getIssueDate)
                        .thenComparing(SalesInvoice::getNumber))
                .toList();
    }

    private SalesInvoiceReportDTO.Row toInvoiceRow(SalesInvoice invoice) {
        BigDecimal paid = invoice.getPayments().stream()
                .filter(SalesInvoicePayment::isPaid)
                .map(SalesInvoicePayment::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        // En una factura anulada ya no queda nada por cobrar.
        BigDecimal pending = invoice.getStatus() == InvoiceStatus.CANCELLED
                ? BigDecimal.ZERO
                : invoice.getPayments().stream()
                        .filter(payment -> !payment.isPaid())
                        .map(SalesInvoicePayment::getAmount)
                        .reduce(BigDecimal.ZERO, BigDecimal::add);

        Customer customer = invoice.getCustomer();

        return new SalesInvoiceReportDTO.Row(
                invoice.getId(),
                invoice.getNumber(),
                invoice.getIssueDate(),
                fullName(customer),
                customer.getDniCif(),
                invoice.getSubtotal(),
                invoice.getIvaAmount(),
                invoice.getTotal(),
                invoice.getStatus(),
                invoice.getRectifiedInvoice() != null ? invoice.getRectifiedInvoice().getNumber() : null,
                paid,
                pending);
    }

    private SalesPaymentReportDTO.Row toPaymentRow(SalesInvoice invoice, SalesInvoicePayment payment) {
        return new SalesPaymentReportDTO.Row(
                payment.getId(),
                invoice.getId(),
                invoice.getNumber(),
                invoice.getIssueDate(),
                invoice.getStatus(),
                fullName(invoice.getCustomer()),
                payment.getDueDate(),
                payment.getAmount(),
                payment.isPaid(),
                payment.getPaymentDate(),
                payment.getMethod());
    }

    private String fullName(Customer customer) {
        return customer.getSurname() == null || customer.getSurname().isBlank()
                ? customer.getName()
                : customer.getName() + " " + customer.getSurname();
    }

    private <T> BigDecimal sum(List<T> rows, Function<T, BigDecimal> getter) {
        return rows.stream().map(getter).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private BigDecimal sumPayments(List<SalesPaymentReportDTO.Row> rows, boolean paid) {
        return rows.stream()
                .filter(row -> row.paid() == paid)
                .map(SalesPaymentReportDTO.Row::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
