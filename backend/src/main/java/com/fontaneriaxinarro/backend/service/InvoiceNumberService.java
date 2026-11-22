package com.fontaneriaxinarro.backend.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.fontaneriaxinarro.backend.model.entity.InvoiceSequence;
import com.fontaneriaxinarro.backend.model.entity.RectificationSequence;
import com.fontaneriaxinarro.backend.repository.IInvoiceSequenceRepository;
import com.fontaneriaxinarro.backend.repository.IRectificationSequenceRepository;

@Service
public class InvoiceNumberService {

    private static final String NUMBER_FORMAT = "F-%d-%04d";

    private static final String RECTIFICATION_FORMAT = "R-%d-%04d";

    private final IInvoiceSequenceRepository invoiceSequenceRepository;
    private final IRectificationSequenceRepository rectificationSequenceRepository;

    public InvoiceNumberService(IInvoiceSequenceRepository invoiceSequenceRepository,
            IRectificationSequenceRepository rectificationSequenceRepository) {
        this.invoiceSequenceRepository = invoiceSequenceRepository;
        this.rectificationSequenceRepository = rectificationSequenceRepository;
    }

    /**
     * Siguiente número de la serie de facturas rectificativas del año, con formato R-2026-0001.
     * Las mismas garantías que nextNumber: dentro de la transacción de quien la emite y sin huecos.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public String nextRectificationNumber(int year) {
        RectificationSequence sequence = rectificationSequenceRepository.findByYearForUpdate(year)
                .orElseGet(() -> {
                    RectificationSequence newSequence = new RectificationSequence();
                    newSequence.setYear(year);
                    newSequence.setLastNumber(0);
                    return newSequence;
                });

        sequence.setLastNumber(sequence.getLastNumber() + 1);
        rectificationSequenceRepository.save(sequence);

        return String.format(RECTIFICATION_FORMAT, year, sequence.getLastNumber());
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
