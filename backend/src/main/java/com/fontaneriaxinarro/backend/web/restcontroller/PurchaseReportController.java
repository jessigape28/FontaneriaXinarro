package com.fontaneriaxinarro.backend.web.restcontroller;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fontaneriaxinarro.backend.model.dto.PurchaseInvoiceReportDTO;
import com.fontaneriaxinarro.backend.model.dto.PurchasePaymentReportDTO;
import com.fontaneriaxinarro.backend.service.PurchaseReportService;

@RestController
@RequestMapping("/api/reports")
public class PurchaseReportController {

    private final PurchaseReportService purchaseReportService;

    public PurchaseReportController(PurchaseReportService purchaseReportService) {
        this.purchaseReportService = purchaseReportService;
    }

    // from y to son fechas de la factura del proveedor (AAAA-MM-DD), ambas incluidas. Todos los filtros son opcionales.
    @GetMapping("/purchase-invoices")
    public PurchaseInvoiceReportDTO invoices(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Long supplierId) {
        return purchaseReportService.invoices(from, to, supplierId);
    }

    // paid: true = solo pagados, false = solo pendientes, sin indicar = todos.
    @GetMapping("/purchase-payments")
    public PurchasePaymentReportDTO payments(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Long supplierId,
            @RequestParam(required = false) Long invoiceId,
            @RequestParam(required = false) Boolean paid) {
        return purchaseReportService.payments(from, to, supplierId, invoiceId, paid);
    }
}
