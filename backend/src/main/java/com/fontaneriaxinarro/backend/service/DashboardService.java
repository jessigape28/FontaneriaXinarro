package com.fontaneriaxinarro.backend.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fontaneriaxinarro.backend.model.dto.DashboardDTO;
import com.fontaneriaxinarro.backend.model.entity.Customer;
import com.fontaneriaxinarro.backend.model.entity.SalesInvoice;
import com.fontaneriaxinarro.backend.model.enums.InvoiceStatus;
import com.fontaneriaxinarro.backend.model.enums.PaymentTerm;
import com.fontaneriaxinarro.backend.repository.IPurchaseInvoiceRepository;
import com.fontaneriaxinarro.backend.repository.ISalesInvoiceRepository;

/** Cifras de la pantalla de inicio y de los contadores del menú. */
@Service
@Transactional(readOnly = true)
public class DashboardService {

    private static final int TOP_OVERDUE = 5;
    private static final int DRAFT_MAX_DAYS = 15;

    private final ISalesInvoiceRepository salesInvoiceRepository;
    private final IPurchaseInvoiceRepository purchaseInvoiceRepository;

    public DashboardService(ISalesInvoiceRepository salesInvoiceRepository,
            IPurchaseInvoiceRepository purchaseInvoiceRepository) {
        this.salesInvoiceRepository = salesInvoiceRepository;
        this.purchaseInvoiceRepository = purchaseInvoiceRepository;
    }

    public DashboardDTO summary() {
        LocalDate today = LocalDate.now();

        DashboardDTO.Block sales = block(
                salesInvoiceRepository.findByStatus(InvoiceStatus.PENDING).stream()
                        .map(invoice -> new InvoiceView(invoice.getId(), invoice.getNumber(),
                                partyName(invoice.getCustomer()), invoice.getPaymentTerm(),
                                invoice.getPayments().stream()
                                        .filter(payment -> !payment.isPaid())
                                        .map(payment -> new DueView(payment.getDueDate(), payment.getAmount()))
                                        .toList()))
                        .toList(),
                today);

        DashboardDTO.Block purchases = block(
                purchaseInvoiceRepository.findByStatus(InvoiceStatus.PENDING).stream()
                        .map(invoice -> new InvoiceView(invoice.getId(), invoice.getNumber(),
                                invoice.getSupplier().getName(), invoice.getPaymentTerm(),
                                invoice.getPayments().stream()
                                        .filter(payment -> !payment.isPaid())
                                        .map(payment -> new DueView(payment.getDueDate(), payment.getAmount()))
                                        .toList()))
                        .toList(),
                today);

        long staleDrafts = salesInvoiceRepository.findByStatus(InvoiceStatus.DRAFT).stream()
                .filter(draft -> isStale(draft, today))
                .count();

        return new DashboardDTO(sales, purchases, staleDrafts);
    }

    private boolean isStale(SalesInvoice draft, LocalDate today) {
        return draft.getCreatedAt().plusDays(DRAFT_MAX_DAYS).isBefore(today);
    }

    // Vista común de una factura de venta o de compra: solo lo que hace falta para sumar y ordenar.
    private record DueView(LocalDate dueDate, BigDecimal amount) {}

    private record InvoiceView(Long id, String number, String partyName, PaymentTerm term, List<DueView> unpaid) {}

    private DashboardDTO.Block block(List<InvoiceView> pendingInvoices, LocalDate today) {
        long pendingCount = 0;
        BigDecimal pendingAmount = BigDecimal.ZERO;
        BigDecimal overdueAmount = BigDecimal.ZERO;
        List<DashboardDTO.Overdue> overdue = new ArrayList<>();

        for (InvoiceView invoice : pendingInvoices) {
            if (invoice.unpaid().isEmpty()) {
                continue;
            }

            pendingCount++;
            pendingAmount = pendingAmount.add(sum(invoice.unpaid(), DueView::amount));

            // Al contado no hay plazo: no se considera vencida.
            if (invoice.term() == PaymentTerm.CASH) {
                continue;
            }

            List<DueView> late = invoice.unpaid().stream()
                    .filter(due -> due.dueDate().isBefore(today))
                    .toList();

            if (late.isEmpty()) {
                continue;
            }

            BigDecimal lateAmount = sum(late, DueView::amount);
            overdueAmount = overdueAmount.add(lateAmount);
            overdue.add(new DashboardDTO.Overdue(invoice.id(), invoice.number(), invoice.partyName(),
                    late.stream().map(DueView::dueDate).min(Comparator.naturalOrder()).orElseThrow(), lateAmount));
        }

        List<DashboardDTO.Overdue> top = overdue.stream()
                .sorted(Comparator.comparing(DashboardDTO.Overdue::dueDate))
                .limit(TOP_OVERDUE)
                .toList();

        return new DashboardDTO.Block(pendingCount, pendingAmount, overdue.size(), overdueAmount, top);
    }

    private BigDecimal sum(List<DueView> dues, Function<DueView, BigDecimal> getter) {
        return dues.stream().map(getter).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private String partyName(Customer customer) {
        return customer.getSurname() == null || customer.getSurname().isBlank()
                ? customer.getName()
                : customer.getName() + " " + customer.getSurname();
    }
}
