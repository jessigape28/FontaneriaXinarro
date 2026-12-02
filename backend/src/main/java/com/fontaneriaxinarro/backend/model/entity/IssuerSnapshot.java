package com.fontaneriaxinarro.backend.model.entity;

import java.time.LocalDateTime;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.fontaneriaxinarro.backend.model.enums.Province;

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
 * Cómo eran los datos de la empresa (logotipo incluido) cuando se emitieron unas facturas. Cada factura emitida
 * apunta a una de estas copias, así que cambiar la ficha de la empresa solo afecta a las facturas posteriores.
 * Una copia no se modifica nunca; se crea una nueva solo cuando los datos cambian, y la comparten todas las
 * facturas emitidas mientras no vuelvan a cambiar (así el logotipo no se repite en cada factura).
 */
@Entity
@Table(name = "issuer_snapshots")
@Getter
@Setter
@NoArgsConstructor
public class IssuerSnapshot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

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

    @Column(length = 34)
    private String iban;

    @Column(name = "invoice_footer", columnDefinition = "TEXT")
    private String invoiceFooter;

    @JdbcTypeCode(SqlTypes.VARBINARY)
    @Column(name = "logo", length = 1_048_576)
    private byte[] logo;

    @Column(name = "logo_content_type", length = 30)
    private String logoContentType;
}
