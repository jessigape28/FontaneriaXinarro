package com.fontaneriaxinarro.backend.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fontaneriaxinarro.backend.model.dto.PurchaseInvoiceReportDTO;
import com.fontaneriaxinarro.backend.model.dto.PurchasePaymentReportDTO;
import com.fontaneriaxinarro.backend.model.entity.PurchaseInvoice;
import com.fontaneriaxinarro.backend.model.entity.PurchaseInvoicePayment;
import com.fontaneriaxinarro.backend.repository.IPurchaseInvoiceRepository;

/**
 * Listados de facturas y de pagos de compra para los periodos fiscales (trimestres, años...), por la fecha
 * que figura en la factura del proveedor. Sirven, por ejemplo, para el IVA soportado del trimestre.
 */
@Service
@Transactional(readOnly = true)
public class PurchaseReportService {

    private final IPurchaseInvoiceRepository purchaseInvoiceRepository;

    public PurchaseReportService(IPurchaseInvoiceRepository purchaseInvoiceRepository) {
        this.purchaseInvoiceRepository = purchaseInvoiceRepository;
    }

    public PurchaseInvoiceReportDTO invoices(LocalDate from, LocalDate to, Long supplierId) {
        List<PurchaseInvoice> invoices = filterInvoices(from, to, supplierId, null);
        List<PurchaseInvoiceReportDTO.Row> rows = invoices.stream()
                .map(this::toInvoiceRow)
                .toList();

        VatBreakdownBuilder breakdown = new VatBreakdownBuilder();
        invoices.forEach(invoice -> invoice.getLines()
                .forEach(line -> breakdown.add(line.getIvaType(), line.getSubtotal())));

        return new PurchaseInvoiceReportDTO(
                rows,
                sum(rows, PurchaseInvoiceReportDTO.Row::subtotal),
                sum(rows, PurchaseInvoiceReportDTO.Row::ivaAmount),
                sum(rows, PurchaseInvoiceReportDTO.Row::total),
                sum(rows, PurchaseInvoiceReportDTO.Row::paidAmount),
                sum(rows, PurchaseInvoiceReportDTO.Row::pendingAmount),
                breakdown.build());
    }

    /** paid: true = solo pagados, false = solo pendientes, null = todos. */
    public PurchasePaymentReportDTO payments(LocalDate from, LocalDate to, Long supplierId, Long invoiceId,
            Boolean paid) {
        List<PurchasePaymentReportDTO.Row> rows = filterInvoices(from, to, supplierId, invoiceId).stream()
                .flatMap(invoice -> invoice.getPayments().stream()
                        .filter(payment -> paid == null || payment.isPaid() == paid)
                        .sorted(Comparator.comparing(PurchaseInvoicePayment::getDueDate)
                                .thenComparing(PurchaseInvoicePayment::getId))
                        .map(payment -> toPaymentRow(invoice, payment)))
                .toList();

        return new PurchasePaymentReportDTO(
                rows,
                sumPayments(rows, true),
                sumPayments(rows, false));
    }

    // Facturas del periodo por fecha de factura, de más antigua a más reciente.
    private List<PurchaseInvoice> filterInvoices(LocalDate from, LocalDate to, Long supplierId, Long invoiceId) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new IllegalArgumentException("La fecha inicial no puede ser posterior a la final");
        }

        return purchaseInvoiceRepository.findAll().stream()
                .filter(invoice -> invoice.getIssueDate() != null)
                .filter(invoice -> from == null || !invoice.getIssueDate().isBefore(from))
                .filter(invoice -> to == null || !invoice.getIssueDate().isAfter(to))
                .filter(invoice -> supplierId == null || invoice.getSupplier().getId().equals(supplierId))
                .filter(invoice -> invoiceId == null || invoice.getId().equals(invoiceId))
                .sorted(Comparator.comparing(PurchaseInvoice::getIssueDate)
                        .thenComparing(PurchaseInvoice::getNumber, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    private PurchaseInvoiceReportDTO.Row toInvoiceRow(PurchaseInvoice invoice) {
        BigDecimal paid = invoice.getPayments().stream()
                .filter(PurchaseInvoicePayment::isPaid)
                .map(PurchaseInvoicePayment::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal pending = invoice.getPayments().stream()
                .filter(payment -> !payment.isPaid())
                .map(PurchaseInvoicePayment::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        return new PurchaseInvoiceReportDTO.Row(
                invoice.getId(),
                invoice.getNumber(),
                invoice.getIssueDate(),
                invoice.getSupplier().getName(),
                invoice.getSupplier().getCif(),
                invoice.getSubtotal(),
                invoice.getIvaAmount(),
                invoice.getTotal(),
                invoice.getStatus(),
                paid,
                pending);
    }

    private PurchasePaymentReportDTO.Row toPaymentRow(PurchaseInvoice invoice, PurchaseInvoicePayment payment) {
        return new PurchasePaymentReportDTO.Row(
                payment.getId(),
                invoice.getId(),
                invoice.getNumber(),
                invoice.getIssueDate(),
                invoice.getStatus(),
                invoice.getSupplier().getName(),
                payment.getDueDate(),
                payment.getAmount(),
                payment.isPaid(),
                payment.getPaymentDate(),
                payment.getMethod());
    }

    private <T> BigDecimal sum(List<T> rows, Function<T, BigDecimal> getter) {
        return rows.stream().map(getter).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private BigDecimal sumPayments(List<PurchasePaymentReportDTO.Row> rows, boolean paid) {
        return rows.stream()
                .filter(row -> row.paid() == paid)
                .map(PurchasePaymentReportDTO.Row::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
