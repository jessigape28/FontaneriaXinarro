package com.fontaneriaxinarro.backend.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.fontaneriaxinarro.backend.model.dto.InvoiceLineDTO;
import com.fontaneriaxinarro.backend.model.dto.SalesInvoiceChangeDTO;
import com.fontaneriaxinarro.backend.model.dto.SalesInvoiceDTO;
import com.fontaneriaxinarro.backend.model.entity.SalesInvoice;
import com.fontaneriaxinarro.backend.model.entity.SalesInvoiceChange;
import com.fontaneriaxinarro.backend.model.enums.InvoiceChangeKind;
import com.fontaneriaxinarro.backend.model.enums.IvaType;
import com.fontaneriaxinarro.backend.model.enums.PaymentTerm;
import com.fontaneriaxinarro.backend.repository.ISalesInvoiceChangeRepository;
import com.fontaneriaxinarro.backend.security.CurrentUserProvider;

/**
 * Historial de cambios de las facturas de venta emitidas. Compara la factura de antes con la de
 * después y guarda una descripción legible de cada diferencia, junto con quién, cuándo y por qué.
 */
@Service
public class SalesInvoiceChangeService {

    private static final Locale SPAIN = Locale.of("es", "ES");
    private static final String EMPTY = "(vacío)";

    private final ISalesInvoiceChangeRepository changeRepository;
    private final CurrentUserProvider currentUserProvider;

    public SalesInvoiceChangeService(ISalesInvoiceChangeRepository changeRepository,
            CurrentUserProvider currentUserProvider) {
        this.changeRepository = changeRepository;
        this.currentUserProvider = currentUserProvider;
    }

    /**
     * Registra el cambio. MANDATORY: se guarda en la misma transacción que la edición de la factura,
     * así que no puede existir una edición sin su registro ni un registro de una edición que falló.
     * Si los datos no han cambiado, no se registra nada.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(SalesInvoice salesInvoice, SalesInvoiceDTO before, SalesInvoiceDTO after, String reason) {
        List<String> changes = describeChanges(before, after);

        if (changes.isEmpty()) {
            return;
        }

        SalesInvoiceChange change = new SalesInvoiceChange();
        change.setSalesInvoice(salesInvoice);
        change.setChangedAt(LocalDateTime.now());
        change.setChangedBy(currentUserProvider.getCurrentUser());
        change.setKind(InvoiceChangeKind.CHANGE);
        change.setReason(reason);
        change.setSummary(String.join("\n", changes));

        changeRepository.save(change);
    }

    /**
     * Deja constancia de un hecho que no es una edición de datos (por ejemplo, que la factura ha sido
     * anulada por una rectificativa, o un cobro). Mismo registro y mismas garantías que record.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordNote(SalesInvoice salesInvoice, InvoiceChangeKind kind, String reason, String summary) {
        SalesInvoiceChange change = new SalesInvoiceChange();
        change.setSalesInvoice(salesInvoice);
        change.setChangedAt(LocalDateTime.now());
        change.setChangedBy(currentUserProvider.getCurrentUser());
        change.setKind(kind);
        change.setReason(reason);
        change.setSummary(summary);

        changeRepository.save(change);
    }

    @Transactional(readOnly = true)
    public List<SalesInvoiceChangeDTO> findBySalesInvoice(Long salesInvoiceId) {
        return changeRepository.findBySalesInvoiceIdOrderByChangedAtDescIdDesc(salesInvoiceId).stream()
                .map(change -> new SalesInvoiceChangeDTO(
                        change.getId(),
                        change.getChangedAt(),
                        change.getChangedBy().getUsername(),
                        change.getReason(),
                        List.of(change.getSummary().split("\n")),
                        change.getKind() != null ? change.getKind() : InvoiceChangeKind.CHANGE))
                .toList();
    }

    private List<String> describeChanges(SalesInvoiceDTO before, SalesInvoiceDTO after) {
        List<String> changes = new ArrayList<>();

        if (!Objects.equals(before.customerId(), after.customerId())) {
            changes.add("Cliente: " + customerLabel(before) + " → " + customerLabel(after));
        }

        addIfDifferent(changes, "Dirección de facturación", addressLabel(before), addressLabel(after));
        addIfDifferent(changes, "Plazo de pago", termLabel(before.paymentTerm()), termLabel(after.paymentTerm()));
        addIfDifferent(changes, "Referencia", before.reference(), after.reference());
        addIfDifferent(changes, "Notas", before.notes(), after.notes());
        addTextIfDifferent(changes, "Trabajo realizado", before.workDescription(), after.workDescription());

        describeLines(changes, before.lines(), after.lines());

        addMoneyIfDifferent(changes, "Subtotal", before.subtotal(), after.subtotal());
        addMoneyIfDifferent(changes, "IVA", before.ivaAmount(), after.ivaAmount());
        addMoneyIfDifferent(changes, "Total", before.total(), after.total());

        return changes;
    }

    // Las líneas se comparan por posición: la línea 1 de antes con la línea 1 de después, etc.
    private void describeLines(List<String> changes, List<InvoiceLineDTO> before, List<InvoiceLineDTO> after) {
        int max = Math.max(before.size(), after.size());

        for (int i = 0; i < max; i++) {
            InvoiceLineDTO oldLine = i < before.size() ? before.get(i) : null;
            InvoiceLineDTO newLine = i < after.size() ? after.get(i) : null;
            String position = "Línea " + (i + 1);

            if (oldLine == null) {
                changes.add(position + " añadida: " + lineLabel(newLine));
            } else if (newLine == null) {
                changes.add(position + " eliminada: " + lineLabel(oldLine));
            } else {
                List<String> differences = new ArrayList<>();

                addIfDifferent(differences, "artículo", oldLine.itemName(), newLine.itemName());
                addIfDifferent(differences, "descripción", oldLine.description(), newLine.description());
                addIfDifferent(differences, "cantidad",
                        String.valueOf(oldLine.quantity()), String.valueOf(newLine.quantity()));
                addMoneyIfDifferent(differences, "precio", oldLine.unitPrice(), newLine.unitPrice());
                addIfDifferent(differences, "IVA", ivaLabel(oldLine.ivaType()), ivaLabel(newLine.ivaType()));

                if (!differences.isEmpty()) {
                    changes.add(position + " (" + oldLine.description() + "): " + String.join("; ", differences));
                }
            }
        }
    }

    private void addIfDifferent(List<String> changes, String label, String before, String after) {
        String oldValue = isBlank(before) ? null : before.trim();
        String newValue = isBlank(after) ? null : after.trim();

        if (!Objects.equals(oldValue, newValue)) {
            changes.add(label + ": " + (oldValue == null ? EMPTY : oldValue)
                    + " → " + (newValue == null ? EMPTY : newValue));
        }
    }

    // Para textos largos: muestra solo el principio de cada versión, en una línea.
    private void addTextIfDifferent(List<String> changes, String label, String before, String after) {
        String oldValue = isBlank(before) ? null : before.trim();
        String newValue = isBlank(after) ? null : after.trim();

        if (!Objects.equals(oldValue, newValue)) {
            changes.add(label + ": «" + abbreviate(oldValue) + "» → «" + abbreviate(newValue) + "»");
        }
    }

    private String abbreviate(String value) {
        if (value == null) {
            return EMPTY;
        }

        String oneLine = value.replaceAll("\\s+", " ");

        return oneLine.length() > 120 ? oneLine.substring(0, 120) + "…" : oneLine;
    }

    private void addMoneyIfDifferent(List<String> changes, String label, BigDecimal before, BigDecimal after) {
        boolean equal = before == null ? after == null : after != null && before.compareTo(after) == 0;

        if (!equal) {
            changes.add(label + ": " + money(before) + " → " + money(after));
        }
    }

    private String lineLabel(InvoiceLineDTO line) {
        return line.description() + " × " + line.quantity() + " a " + money(line.unitPrice());
    }

    private String customerLabel(SalesInvoiceDTO invoice) {
        return invoice.customerSurname() == null || invoice.customerSurname().isBlank()
                ? invoice.customerName()
                : invoice.customerName() + " " + invoice.customerSurname();
    }

    private String addressLabel(SalesInvoiceDTO invoice) {
        if (invoice.billingStreet() == null) {
            return null;
        }

        return invoice.billingStreet() + ", " + invoice.billingPostalCode() + " " + invoice.billingTown();
    }

    private String money(BigDecimal value) {
        return value == null ? EMPTY : String.format(SPAIN, "%.2f €", value);
    }

    private String termLabel(PaymentTerm term) {
        if (term == null) {
            return null;
        }

        return switch (term) {
            case CASH -> "Al contado";
            case NET_15 -> "15 días";
            case NET_30 -> "30 días";
            case NET_60 -> "60 días";
        };
    }

    private String ivaLabel(IvaType ivaType) {
        if (ivaType == null) {
            return null;
        }

        return switch (ivaType) {
            case EXEMPT -> "Exento (0%)";
            case REDUCED_10 -> "Reducido (10%)";
            case GENERAL_21 -> "General (21%)";
        };
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
