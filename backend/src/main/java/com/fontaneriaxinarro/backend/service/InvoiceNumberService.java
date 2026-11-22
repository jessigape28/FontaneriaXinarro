package com.fontaneriaxinarro.backend.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.fontaneriaxinarro.backend.model.entity.InvoiceSequence;
import com.fontaneriaxinarro.backend.repository.IInvoiceSequenceRepository;

@Service
public class InvoiceNumberService {

    private static final String NUMBER_FORMAT = "F-%d-%04d";

    private final IInvoiceSequenceRepository invoiceSequenceRepository;

    public InvoiceNumberService(IInvoiceSequenceRepository invoiceSequenceRepository) {
        this.invoiceSequenceRepository = invoiceSequenceRepository;
    }

    /**
     * Devuelve el siguiente número de factura del año, con formato F-2026-0001.
     *
     * MANDATORY obliga a llamarlo dentro de la transacción de quien emite la factura. Así el
     * número y la factura se confirman juntos o se deshacen juntos: si emitir falla después de
     * reservar el número, el contador también se revierte y no queda ningún hueco en la serie.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public String nextNumber(int year) {
        InvoiceSequence sequence = invoiceSequenceRepository.findByYearForUpdate(year)
                .orElseGet(() -> {
                    InvoiceSequence newSequence = new InvoiceSequence();
                    newSequence.setYear(year);
                    newSequence.setLastNumber(0);
                    return newSequence;
                });

        sequence.setLastNumber(sequence.getLastNumber() + 1);
        invoiceSequenceRepository.save(sequence);

        return String.format(NUMBER_FORMAT, year, sequence.getLastNumber());
    }
}
