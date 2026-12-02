package com.fontaneriaxinarro.backend.model.entity;

import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.AttributeOverride;
import jakarta.persistence.CascadeType;
import com.fontaneriaxinarro.backend.model.enums.Province;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.FetchType;
import jakarta.persistence.Enumerated;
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

    // Los datos de la empresa emisora tal como estaban al emitir la factura. Null en los borradores. LAZY: la
    // copia lleva el logotipo y no hace falta para listar facturas.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "issuer_snapshot_id")
    private IssuerSnapshot issuer;

    /*
     * Datos del destinatario tal como estaban al emitir la factura. Se guardan en la propia factura porque, si
     * mañana cambia el nombre o la dirección del cliente, las facturas ya emitidas no deben cambiar al
     * reimprimirlas. En un borrador se refrescan cada vez que se guarda y al emitir.
     * billingAddressId es solo el id de la dirección elegida (sin enlace en la base de datos, para que borrar esa
     * dirección del cliente no impida nada); lo que se imprime son los campos billing*.
     */
    @Column(name = "billing_name")
    private String billingName;

    @Column(name = "billing_tax_id", length = 20)
    private String billingTaxId;

    @Column(name = "billing_address_id")
    private Long billingAddressId;

    @Column(name = "billing_street")
    private String billingStreet;

    @Column(name = "billing_postal_code", length = 10)
    private String billingPostalCode;

    @Column(name = "billing_town")
    private String billingTown;

    @Enumerated(EnumType.STRING)
    @Column(name = "billing_province")
    private Province billingProvince;

    @OneToMany(mappedBy = "salesInvoice", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<SalesInvoiceLine> lines = new ArrayList<>();

    @OneToMany(mappedBy = "salesInvoice", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<SalesInvoicePayment> payments = new ArrayList<>(); 

}
