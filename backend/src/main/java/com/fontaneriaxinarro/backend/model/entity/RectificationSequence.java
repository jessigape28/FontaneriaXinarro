package com.fontaneriaxinarro.backend.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Contador de facturas rectificativas por año. Es una serie independiente de la de las facturas
 * ordinarias (R-2026-0001...), y también debe ser correlativa y sin huecos.
 */
@Entity
@Table(name = "rectification_sequences")
@Getter
@Setter
@NoArgsConstructor
public class RectificationSequence {

    @Id
    @Column(name = "invoice_year")
    private Integer year;

    @Column(name = "last_number", nullable = false)
    private Integer lastNumber;
}
