package com.fontaneriaxinarro.backend.model.entity;

import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
// El número de factura lo pone el proveedor: dos proveedores distintos pueden repetirlo,
// pero un mismo proveedor no.
@Table(name = "purchase_invoices",
        uniqueConstraints = @UniqueConstraint(columnNames = { "supplier_id", "number" }))
@Getter
@Setter
@NoArgsConstructor
public class PurchaseInvoice extends Invoice {

    @ManyToOne
    @JoinColumn(name = "supplier_id", nullable = false)
    private Supplier supplier;

    @OneToMany(mappedBy = "purchaseInvoice", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<PurchaseInvoiceLine> lines = new ArrayList<>();

    @OneToMany(mappedBy = "purchaseInvoice", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<PurchaseInvoicePayment> payments = new ArrayList<>();
}
