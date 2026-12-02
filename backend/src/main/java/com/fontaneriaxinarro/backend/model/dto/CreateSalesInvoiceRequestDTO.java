package com.fontaneriaxinarro.backend.model.dto;

import java.util.List;

import com.fontaneriaxinarro.backend.model.enums.PaymentTerm;

public record CreateSalesInvoiceRequestDTO(
    Long customerId,
    PaymentTerm paymentTerm,
    String reference,
    String notes,
    String workDescription,
    List<CreateInvoiceLineRequestDTO> invoiceLines,
    // Motivo del cambio: obligatorio al editar una factura ya emitida, se ignora en los borradores.
    String reason,
    // Dirección del cliente que se imprime en la factura. Sin indicar, la primera del cliente.
    Long billingAddressId
) {

}
