package com.fontaneriaxinarro.backend.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Contador de facturas emitidas por año. Hay una fila por año, y lastNumber es el último
 * número ya usado. La numeración de las facturas de venta debe ser correlativa y sin huecos.
 */
@Entity
@Table(name = "invoice_sequences")
@Getter
@Setter
@NoArgsConstructor
public class InvoiceSequence {

    @Id
    @Column(name = "invoice_year")
    private Integer year;

    @Column(name = "last_number", nullable = false)
    private Integer lastNumber;
}
