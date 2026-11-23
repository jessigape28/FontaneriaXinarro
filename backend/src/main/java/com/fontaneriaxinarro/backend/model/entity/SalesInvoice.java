package com.fontaneriaxinarro.backend.model.entity;

import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.AttributeOverride;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "sales_invoices")
@Getter
@Setter
@NoArgsConstructor
@AttributeOverride(name = "number", column = @Column(unique = true))
public class SalesInvoice extends Invoice{

    // Descripción, a menudo larga, del trabajo realizado. Sale impresa en la factura de venta.
    @Column(name = "work_description", columnDefinition = "TEXT")
    private String workDescription;

    // Referencia libre y manual (nº de obra, de presupuesto...). No es el número fiscal de la
    // factura, que se asigna al emitirla y debe ser correlativo.
    @Column(length = 60)
    private String reference;

    // Solo en las facturas rectificativas: la factura original que anulan y el motivo.
    @ManyToOne
    @JoinColumn(name = "rectified_invoice_id")
    private SalesInvoice rectifiedInvoice;

    @Column(name = "rectification_reason", length = 500)
    private String rectificationReason;

    @ManyToOne
    @JoinColumn(name = "customer_id", nullable = false)
    private Customer customer;

    @OneToMany(mappedBy = "salesInvoice", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<SalesInvoiceLine> lines = new ArrayList<>();

    @OneToMany(mappedBy = "salesInvoice", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<SalesInvoicePayment> payments = new ArrayList<>(); 

}
