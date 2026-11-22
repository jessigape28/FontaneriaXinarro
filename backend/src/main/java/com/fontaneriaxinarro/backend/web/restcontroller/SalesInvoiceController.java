package com.fontaneriaxinarro.backend.web.restcontroller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fontaneriaxinarro.backend.model.dto.CreateSalesInvoiceRequestDTO;
import com.fontaneriaxinarro.backend.model.dto.RectifySalesInvoiceRequestDTO;
import com.fontaneriaxinarro.backend.model.dto.RegisterPaymentRequestDTO;
import com.fontaneriaxinarro.backend.model.dto.UndoPaymentRequestDTO;
import com.fontaneriaxinarro.backend.model.dto.SalesInvoiceChangeDTO;
import com.fontaneriaxinarro.backend.model.dto.SalesInvoiceDTO;
import com.fontaneriaxinarro.backend.model.dto.SalesInvoiceSummaryDTO;
import com.fontaneriaxinarro.backend.service.SalesInvoiceService;

@RestController
@RequestMapping("/api/sales-invoices")
public class SalesInvoiceController {

    private final SalesInvoiceService salesInvoiceService;

    public SalesInvoiceController(SalesInvoiceService salesInvoiceService) {
        this.salesInvoiceService = salesInvoiceService;
    }

    @GetMapping
    public List<SalesInvoiceSummaryDTO> findAll() {
        return salesInvoiceService.findAll();
    }

    @GetMapping("/{id}")
    public SalesInvoiceDTO findById(@PathVariable Long id) {
        return salesInvoiceService.findById(id);
    }

    @PostMapping
    public ResponseEntity<SalesInvoiceDTO> createSalesInvoice(@RequestBody CreateSalesInvoiceRequestDTO request) {
        SalesInvoiceDTO createdSalesInvoice = salesInvoiceService.createDraft(request);

        return ResponseEntity.status(HttpStatus.CREATED).body(createdSalesInvoice);
    }

    @PutMapping("/{id}")
    public SalesInvoiceDTO updateSalesInvoice(@PathVariable Long id,
            @RequestBody CreateSalesInvoiceRequestDTO request) {
        return salesInvoiceService.update(id, request);
    }

    @GetMapping("/{id}/changes")
    public List<SalesInvoiceChangeDTO> findChanges(@PathVariable Long id) {
        return salesInvoiceService.findChanges(id);
    }

    @PostMapping("/{id}/rectify")
    public ResponseEntity<SalesInvoiceDTO> rectifySalesInvoice(@PathVariable Long id,
            @RequestBody RectifySalesInvoiceRequestDTO request) {
        SalesInvoiceDTO rectification = salesInvoiceService.rectify(id, request.reason());

        return ResponseEntity.status(HttpStatus.CREATED).body(rectification);
    }

    @PostMapping("/{id}/payments/{paymentId}/collect")
    public SalesInvoiceDTO registerPayment(@PathVariable Long id, @PathVariable Long paymentId,
            @RequestBody RegisterPaymentRequestDTO request) {
        return salesInvoiceService.registerPayment(id, paymentId, request);
    }

    @PostMapping("/{id}/payments/{paymentId}/undo")
    public SalesInvoiceDTO undoPayment(@PathVariable Long id, @PathVariable Long paymentId,
            @RequestBody UndoPaymentRequestDTO request) {
        return salesInvoiceService.undoPayment(id, paymentId, request.reason());
    }

    @PostMapping("/{id}/issue")
    public SalesInvoiceDTO issueSalesInvoice(@PathVariable Long id) {
        return salesInvoiceService.issue(id);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteSalesInvoice(@PathVariable Long id) {
        salesInvoiceService.deleteSalesInvoice(id);

        return ResponseEntity.noContent().build();
    }
}
