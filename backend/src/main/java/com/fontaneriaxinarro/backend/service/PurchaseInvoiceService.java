package com.fontaneriaxinarro.backend.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fontaneriaxinarro.backend.exception.ResourceNotFoundException;
import com.fontaneriaxinarro.backend.model.dto.CreateInvoiceLineRequestDTO;
import com.fontaneriaxinarro.backend.model.dto.CreatePurchaseInvoiceRequestDTO;
import com.fontaneriaxinarro.backend.model.dto.InvoiceLineDTO;
import com.fontaneriaxinarro.backend.model.dto.InvoicePaymentDTO;
import com.fontaneriaxinarro.backend.model.dto.PurchaseInvoiceDTO;
import com.fontaneriaxinarro.backend.model.dto.PurchaseInvoiceSummaryDTO;
import com.fontaneriaxinarro.backend.model.dto.RegisterPaymentRequestDTO;
import com.fontaneriaxinarro.backend.model.entity.Item;
import com.fontaneriaxinarro.backend.model.entity.PurchaseInvoice;
import com.fontaneriaxinarro.backend.model.entity.PurchaseInvoiceLine;
import com.fontaneriaxinarro.backend.model.entity.PurchaseInvoicePayment;
import com.fontaneriaxinarro.backend.model.entity.Supplier;
import com.fontaneriaxinarro.backend.model.enums.InvoiceStatus;
import com.fontaneriaxinarro.backend.repository.IItemRepository;
import com.fontaneriaxinarro.backend.repository.IPurchaseInvoiceRepository;
import com.fontaneriaxinarro.backend.repository.ISupplierRepository;
import com.fontaneriaxinarro.backend.security.CurrentUserProvider;

/**
 * Facturas de compra: las que nos emiten los proveedores. El número y la fecha son los de la factura del
 * proveedor, así que no hay borrador ni numeración propia: nacen pendientes de pago y se pueden corregir
 * mientras no tengan pagos registrados.
 */
@Service
public class PurchaseInvoiceService {

    private final IPurchaseInvoiceRepository purchaseInvoiceRepository;
    private final ISupplierRepository supplierRepository;
    private final IItemRepository itemRepository;
    private final CurrentUserProvider currentUserProvider;

    public PurchaseInvoiceService(IPurchaseInvoiceRepository purchaseInvoiceRepository,
                                ISupplierRepository supplierRepository,
                                IItemRepository itemRepository,
                                CurrentUserProvider currentUserProvider) {

        this.purchaseInvoiceRepository = purchaseInvoiceRepository;
        this.supplierRepository = supplierRepository;
        this.itemRepository = itemRepository;
        this.currentUserProvider = currentUserProvider;
    }

    public List<PurchaseInvoiceSummaryDTO> findAll() {
        return purchaseInvoiceRepository.findAll().stream()
                .map(this::convertToSummaryDTO)
                .toList();
    }

    public PurchaseInvoiceDTO findById(Long id) {
        return convertToDTO(findInvoice(id));
    }

    @Transactional
    public PurchaseInvoiceDTO createPurchaseInvoice(CreatePurchaseInvoiceRequestDTO request) {
        PurchaseInvoice purchaseInvoice = new PurchaseInvoice();
        purchaseInvoice.setStatus(InvoiceStatus.PENDING);
        purchaseInvoice.setCreatedAt(LocalDate.now());
        purchaseInvoice.setCreatedBy(currentUserProvider.getCurrentUser());

        applyRequest(purchaseInvoice, request, null);

        return convertToDTO(purchaseInvoiceRepository.save(purchaseInvoice));
    }

    /**
     * Sustituye los datos, las líneas y los vencimientos de la factura por los de la petición.
     * Solo se puede si no hay ningún pago registrado: si lo hay, hay que deshacerlo antes, para que los
     * pagos nunca queden desajustados con los importes.
     */
    @Transactional
    public PurchaseInvoiceDTO update(Long id, CreatePurchaseInvoiceRequestDTO request) {
        PurchaseInvoice purchaseInvoice = findInvoice(id);

        if (purchaseInvoice.getPayments().stream().anyMatch(PurchaseInvoicePayment::isPaid)) {
            throw new IllegalArgumentException(
                    "No se puede editar una factura con pagos registrados. Deshaz primero los pagos");
        }

        // orphanRemoval borra de la base de datos las líneas y vencimientos antiguos al vaciar las listas.
        purchaseInvoice.getLines().clear();
        purchaseInvoice.getPayments().clear();

        applyRequest(purchaseInvoice, request, id);

        return convertToDTO(purchaseInvoiceRepository.save(purchaseInvoice));
    }

    public void deletePurchaseInvoice(Long id) {
        PurchaseInvoice purchaseInvoice = findInvoice(id);

        if (purchaseInvoice.getPayments().stream().anyMatch(PurchaseInvoicePayment::isPaid)) {
            throw new IllegalArgumentException(
                    "No se puede borrar una factura con pagos registrados. Deshaz primero los pagos");
        }

        purchaseInvoiceRepository.deleteById(id);
    }

    /**
     * Registra el pago de un vencimiento. Si el importe es menor que el del vencimiento (pago a cuenta),
     * este se divide en la parte pagada y la que queda pendiente, con el mismo vencimiento. Cuando todo
     * está pagado, la factura pasa a PAGADA.
     */
    @Transactional
    public PurchaseInvoiceDTO registerPayment(Long invoiceId, Long paymentId, RegisterPaymentRequestDTO request) {
        PurchaseInvoice purchaseInvoice = findInvoice(invoiceId);

        if (purchaseInvoice.getStatus() != InvoiceStatus.PENDING) {
            throw new IllegalArgumentException("Solo se pueden registrar pagos en facturas pendientes de pago");
        }

        PurchaseInvoicePayment payment = findPayment(purchaseInvoice, paymentId);

        if (payment.isPaid()) {
            throw new IllegalArgumentException("Este vencimiento ya está pagado");
        }

        if (request.amount() == null || request.amount().signum() <= 0) {
            throw new IllegalArgumentException("El importe pagado debe ser mayor que cero");
        }

        if (request.method() == null) {
            throw new IllegalArgumentException("Indica la forma de pago");
        }

        BigDecimal amount = request.amount().setScale(2, RoundingMode.HALF_UP);

        if (amount.compareTo(payment.getAmount()) > 0) {
            throw new IllegalArgumentException("El importe pagado no puede ser mayor que el del vencimiento ("
                    + formatMoney(payment.getAmount()) + ")");
        }

        LocalDate today = LocalDate.now();
        LocalDate paymentDate = request.paymentDate() != null ? request.paymentDate() : today;

        if (paymentDate.isAfter(today)) {
            throw new IllegalArgumentException("La fecha de pago no puede ser futura");
        }

        BigDecimal remaining = payment.getAmount().subtract(amount);

        if (remaining.signum() > 0) {
            PurchaseInvoicePayment rest = new PurchaseInvoicePayment();
            rest.setPurchaseInvoice(purchaseInvoice);
            rest.setDueDate(payment.getDueDate());
            rest.setAmount(remaining);
            rest.setPaid(false);
            purchaseInvoice.getPayments().add(rest);
        }

        payment.setAmount(amount);
        payment.setPaid(true);
        payment.setPaymentDate(paymentDate);
        payment.setMethod(request.method());

        refreshStatus(purchaseInvoice);

        return convertToDTO(purchaseInvoiceRepository.save(purchaseInvoice));
    }

    /**
     * Deshace un pago registrado por error: el vencimiento vuelve a estar pendiente (se junta con otro
     * pendiente del mismo día, si lo hay) y la factura, si estaba pagada, vuelve a pendiente.
     */
    @Transactional
    public PurchaseInvoiceDTO undoPayment(Long invoiceId, Long paymentId) {
        PurchaseInvoice purchaseInvoice = findInvoice(invoiceId);
        PurchaseInvoicePayment payment = findPayment(purchaseInvoice, paymentId);

        if (!payment.isPaid()) {
            throw new IllegalArgumentException("Este vencimiento no está pagado");
        }

        payment.setPaid(false);
        payment.setPaymentDate(null);
        payment.setMethod(null);

        PurchaseInvoicePayment samePending = purchaseInvoice.getPayments().stream()
                .filter(other -> other != payment && !other.isPaid()
                        && other.getDueDate().equals(payment.getDueDate()))
                .findFirst()
                .orElse(null);

        if (samePending != null) {
            samePending.setAmount(samePending.getAmount().add(payment.getAmount()));
            // orphanRemoval borra la fila al sacarla de la lista.
            purchaseInvoice.getPayments().remove(payment);
        }

        refreshStatus(purchaseInvoice);

        return convertToDTO(purchaseInvoiceRepository.save(purchaseInvoice));
    }

    private PurchaseInvoice findInvoice(Long id) {
        return purchaseInvoiceRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("PurchaseInvoice not found: " + id));
    }

    private PurchaseInvoicePayment findPayment(PurchaseInvoice purchaseInvoice, Long paymentId) {
        return purchaseInvoice.getPayments().stream()
                .filter(payment -> payment.getId().equals(paymentId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found: " + paymentId));
    }

    // La factura está pagada si no queda ningún vencimiento pendiente.
    private void refreshStatus(PurchaseInvoice purchaseInvoice) {
        boolean allPaid = purchaseInvoice.getPayments().stream().allMatch(PurchaseInvoicePayment::isPaid);

        purchaseInvoice.setStatus(allPaid ? InvoiceStatus.PAID : InvoiceStatus.PENDING);
    }

    /**
     * Rellena los datos, las líneas y los vencimientos, y calcula siempre los importes en el servidor.
     * editingId: la factura que se está editando (null si es nueva), para no chocar consigo misma
     * al comprobar que el número no esté repetido.
     */
    private void applyRequest(PurchaseInvoice purchaseInvoice, CreatePurchaseInvoiceRequestDTO request,
            Long editingId) {
        Supplier supplier = supplierRepository.findById(request.supplierId())
                .orElseThrow(() -> new ResourceNotFoundException("Supplier not found: " + request.supplierId()));

        String number = request.number() == null ? "" : request.number().strip();

        if (number.isEmpty()) {
            throw new IllegalArgumentException("Indica el número de la factura del proveedor");
        }

        if (request.issueDate() == null) {
            throw new IllegalArgumentException("Indica la fecha de la factura");
        }

        if (request.issueDate().isAfter(LocalDate.now())) {
            throw new IllegalArgumentException("La fecha de la factura no puede ser futura");
        }

        boolean duplicated = editingId == null
                ? purchaseInvoiceRepository.existsBySupplierIdAndNumberIgnoreCase(supplier.getId(), number)
                : purchaseInvoiceRepository.existsBySupplierIdAndNumberIgnoreCaseAndIdNot(
                        supplier.getId(), number, editingId);

        if (duplicated) {
            throw new IllegalArgumentException("Ya existe una factura de este proveedor con el número " + number);
        }

        if (request.lines() == null || request.lines().isEmpty()) {
            throw new IllegalArgumentException("La factura necesita al menos una línea");
        }

        purchaseInvoice.setSupplier(supplier);
        purchaseInvoice.setNumber(number);
        purchaseInvoice.setIssueDate(request.issueDate());
        purchaseInvoice.setPaymentTerm(request.paymentTerm());
        purchaseInvoice.setNotes(request.notes());

        BigDecimal subtotal = BigDecimal.ZERO;
        BigDecimal ivaAmount = BigDecimal.ZERO;

        for (CreateInvoiceLineRequestDTO lineRequest : request.lines()) {
            PurchaseInvoiceLine line = buildLine(purchaseInvoice, lineRequest);

            purchaseInvoice.getLines().add(line);

            BigDecimal lineIva = line.getSubtotal()
                    .multiply(line.getIvaType().getPorcentaje())
                    .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);

            subtotal = subtotal.add(line.getSubtotal());
            ivaAmount = ivaAmount.add(lineIva);
        }

        purchaseInvoice.setSubtotal(subtotal);
        purchaseInvoice.setIvaAmount(ivaAmount);
        purchaseInvoice.setTotal(subtotal.add(ivaAmount));

        purchaseInvoice.getPayments().addAll(buildPayments(purchaseInvoice, request.payments()));
    }

    // En una compra el artículo es opcional: sin él, la línea necesita descripción y precio propios.
    private PurchaseInvoiceLine buildLine(PurchaseInvoice purchaseInvoice, CreateInvoiceLineRequestDTO lineRequest) {
        Item item = lineRequest.itemId() == null
                ? null
                : itemRepository.findById(lineRequest.itemId())
                        .orElseThrow(() -> new ResourceNotFoundException("Item not found: " + lineRequest.itemId()));

        String description = lineRequest.description() == null ? "" : lineRequest.description().strip();

        if (description.isEmpty() && item != null) {
            description = item.getName();
        }

        if (description.isEmpty()) {
            throw new IllegalArgumentException("Cada línea necesita un artículo o una descripción");
        }

        BigDecimal unitPrice = lineRequest.unitPrice() != null
                ? lineRequest.unitPrice()
                : item != null ? item.getPrice() : null;

        if (unitPrice == null) {
            throw new IllegalArgumentException("La línea \"" + description + "\" necesita un precio");
        }

        if (lineRequest.quantity() == null || lineRequest.quantity() <= 0) {
            throw new IllegalArgumentException("La cantidad de cada línea debe ser mayor que cero");
        }

        if (lineRequest.ivaType() == null) {
            throw new IllegalArgumentException("Indica el IVA de la línea \"" + description + "\"");
        }

        PurchaseInvoiceLine line = new PurchaseInvoiceLine();
        line.setPurchaseInvoice(purchaseInvoice);
        line.setItem(item);
        line.setDescription(description);
        line.setQuantity(lineRequest.quantity());
        line.setUnitPrice(unitPrice);
        line.setIvaType(lineRequest.ivaType());
        line.setSubtotal(unitPrice
                .multiply(BigDecimal.valueOf(lineRequest.quantity()))
                .setScale(2, RoundingMode.HALF_UP));

        return line;
    }

    /**
     * Vencimientos de la factura. Sin vencimientos en la petición: uno solo, por el total, a la fecha de la
     * factura más los días del plazo. Con ellos: se usan tal cual (proveedores que dividen el pago), y su
     * suma tiene que ser exactamente el total.
     */
    private List<PurchaseInvoicePayment> buildPayments(PurchaseInvoice purchaseInvoice,
            List<CreatePurchaseInvoiceRequestDTO.Installment> installments) {

        if (installments == null || installments.isEmpty()) {
            int termDays = purchaseInvoice.getPaymentTerm() != null ? purchaseInvoice.getPaymentTerm().getDays() : 0;

            return List.of(newPayment(purchaseInvoice,
                    purchaseInvoice.getIssueDate().plusDays(termDays), purchaseInvoice.getTotal()));
        }

        BigDecimal sum = BigDecimal.ZERO;

        for (CreatePurchaseInvoiceRequestDTO.Installment installment : installments) {
            if (installment.dueDate() == null) {
                throw new IllegalArgumentException("Cada vencimiento necesita una fecha");
            }

            if (installment.dueDate().isBefore(purchaseInvoice.getIssueDate())) {
                throw new IllegalArgumentException("Un vencimiento no puede ser anterior a la fecha de la factura");
            }

            if (installment.amount() == null || installment.amount().signum() <= 0) {
                throw new IllegalArgumentException("El importe de cada vencimiento debe ser mayor que cero");
            }

            sum = sum.add(installment.amount().setScale(2, RoundingMode.HALF_UP));
        }

        if (sum.compareTo(purchaseInvoice.getTotal()) != 0) {
            throw new IllegalArgumentException("Los vencimientos suman " + formatMoney(sum)
                    + " y el total de la factura es " + formatMoney(purchaseInvoice.getTotal()));
        }

        return installments.stream()
                .map(installment -> newPayment(purchaseInvoice, installment.dueDate(),
                        installment.amount().setScale(2, RoundingMode.HALF_UP)))
                .toList();
    }

    private PurchaseInvoicePayment newPayment(PurchaseInvoice purchaseInvoice, LocalDate dueDate, BigDecimal amount) {
        PurchaseInvoicePayment payment = new PurchaseInvoicePayment();
        payment.setPurchaseInvoice(purchaseInvoice);
        payment.setDueDate(dueDate);
        payment.setAmount(amount);
        payment.setPaid(false);

        return payment;
    }

    private String formatMoney(BigDecimal value) {
        return String.format(Locale.of("es", "ES"), "%.2f €", value);
    }

    private PurchaseInvoiceDTO convertToDTO(PurchaseInvoice purchaseInvoice) {
        List<InvoiceLineDTO> lineDTOs = purchaseInvoice.getLines().stream()
                .map(this::convertLineToDTO)
                .toList();

        List<InvoicePaymentDTO> paymentDTOs = purchaseInvoice.getPayments().stream()
                .sorted(Comparator.comparing(PurchaseInvoicePayment::getDueDate)
                        .thenComparing(PurchaseInvoicePayment::getId,
                                Comparator.nullsLast(Comparator.naturalOrder())))
                .map(this::convertPaymentToDTO)
                .toList();

        return new PurchaseInvoiceDTO(
            purchaseInvoice.getId(),
            purchaseInvoice.getNumber(),
            purchaseInvoice.getCreatedAt(),
            purchaseInvoice.getIssueDate(),
            purchaseInvoice.getInvoiceFilePath(),
            purchaseInvoice.getPaymentTerm(),
            purchaseInvoice.getSubtotal(),
            purchaseInvoice.getIvaAmount(),
            purchaseInvoice.getTotal(),
            purchaseInvoice.getStatus(),
            purchaseInvoice.getNotes(),
            purchaseInvoice.getSupplier().getId(),
            purchaseInvoice.getSupplier().getName(),
            lineDTOs,
            paymentDTOs,
            purchaseInvoice.getCreatedBy().getId(),
            purchaseInvoice.getCreatedBy().getUsername()
        );
    }

    private PurchaseInvoiceSummaryDTO convertToSummaryDTO(PurchaseInvoice purchaseInvoice) {
        List<PurchaseInvoicePayment> unpaid = purchaseInvoice.getPayments().stream()
                .filter(payment -> !payment.isPaid())
                .toList();

        return new PurchaseInvoiceSummaryDTO(
            purchaseInvoice.getId(),
            purchaseInvoice.getNumber(),
            purchaseInvoice.getIssueDate(),
            purchaseInvoice.getTotal(),
            purchaseInvoice.getStatus(),
            purchaseInvoice.getSupplier().getId(),
            purchaseInvoice.getSupplier().getName(),
            purchaseInvoice.getCreatedBy().getId(),
            purchaseInvoice.getCreatedBy().getUsername(),
            unpaid.stream().map(PurchaseInvoicePayment::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add),
            unpaid.stream().map(PurchaseInvoicePayment::getDueDate).min(Comparator.naturalOrder()).orElse(null),
            purchaseInvoice.getPaymentTerm()
        );
    }

    private InvoiceLineDTO convertLineToDTO(PurchaseInvoiceLine line) {
        return new InvoiceLineDTO(
            line.getId(),
            line.getItem() != null ? line.getItem().getId() : null,
            line.getItem() != null ? line.getItem().getName() : null,
            line.getDescription(),
            line.getQuantity(),
            line.getUnitPrice(),
            line.getIvaType(),
            line.getSubtotal()
        );
    }

    private InvoicePaymentDTO convertPaymentToDTO(PurchaseInvoicePayment payment) {
        return new InvoicePaymentDTO(
            payment.getId(),
            payment.getDueDate(),
            payment.getAmount(),
            payment.isPaid(),
            payment.getPaymentDate(),
            payment.getReceiptFilePath(),
            payment.getMethod()
        );
    }
}
