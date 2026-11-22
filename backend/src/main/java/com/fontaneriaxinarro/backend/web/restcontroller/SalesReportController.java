package com.fontaneriaxinarro.backend.web.restcontroller;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fontaneriaxinarro.backend.model.dto.SalesInvoiceReportDTO;
import com.fontaneriaxinarro.backend.model.dto.SalesPaymentReportDTO;
import com.fontaneriaxinarro.backend.service.SalesReportService;

@RestController
@RequestMapping("/api/reports")
public class SalesReportController {

    private final SalesReportService salesReportService;

    public SalesReportController(SalesReportService salesReportService) {
        this.salesReportService = salesReportService;
    }

    // from y to son fechas de emisión (AAAA-MM-DD), ambas incluidas. Todos los filtros son opcionales.
    @GetMapping("/sales-invoices")
    public SalesInvoiceReportDTO invoices(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Long customerId) {
        return salesReportService.invoices(from, to, customerId);
    }

    // paid: true = solo cobrados, false = solo pendientes, sin indicar = todos.
    @GetMapping("/sales-payments")
    public SalesPaymentReportDTO payments(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) Long invoiceId,
            @RequestParam(required = false) Boolean paid) {
        return salesReportService.payments(from, to, customerId, invoiceId, paid);
    }
}
