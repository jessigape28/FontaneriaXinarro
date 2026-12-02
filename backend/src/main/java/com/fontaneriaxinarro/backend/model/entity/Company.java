package com.fontaneriaxinarro.backend.model.entity;

import com.fontaneriaxinarro.backend.model.enums.Province;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Los datos de la empresa propietaria, la que emite las facturas de venta. Solo hay una fila: es la ficha
 * del propio negocio, no un directorio. Salen impresos en la cabecera de cada factura.
 */
@Entity
@Table(name = "company")
@Getter
@Setter
@NoArgsConstructor
public class Company {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "legal_name", nullable = false)
    private String legalName;

    @Column(name = "trade_name")
    private String tradeName;

    @Column(name = "tax_id", nullable = false, length = 20)
    private String taxId;

    private String address;

    @Column(name = "postal_code", length = 10)
    private String postalCode;

    private String town;

    @Enumerated(EnumType.STRING)
    private Province province;

    @Column(length = 30)
    private String phone;

    private String email;

    private String website;

    // Cuenta en la que se cobra por transferencia; sale en la factura.
    @Column(length = 34)
    private String iban;

    // Logotipo de la cabecera de la factura: la imagen (PNG o JPEG) y su tipo. Sin logotipo, ambos son null.
    @JdbcTypeCode(SqlTypes.VARBINARY)
    @Column(name = "logo", length = 1_048_576)
    private byte[] logo;

    @Column(name = "logo_content_type", length = 30)
    private String logoContentType;

    // Texto libre al pie de la factura (inscripción en el registro, condiciones, agradecimiento...).
    @Column(name = "invoice_footer", columnDefinition = "TEXT")
    private String invoiceFooter;
}
