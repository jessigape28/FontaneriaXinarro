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
import com.fontaneriaxinarro.backend.model.dto.CreateSalesInvoiceRequestDTO;
import com.fontaneriaxinarro.backend.model.dto.RegisterPaymentRequestDTO;
import com.fontaneriaxinarro.backend.model.dto.SalesInvoiceChangeDTO;
import com.fontaneriaxinarro.backend.model.dto.SalesInvoiceDTO;
import com.fontaneriaxinarro.backend.model.dto.SalesInvoiceSummaryDTO;
import com.fontaneriaxinarro.backend.model.dto.InvoiceLineDTO;
import com.fontaneriaxinarro.backend.model.dto.InvoicePaymentDTO;
import com.fontaneriaxinarro.backend.model.entity.Address;
import com.fontaneriaxinarro.backend.model.entity.Customer;
import com.fontaneriaxinarro.backend.model.entity.Item;
import com.fontaneriaxinarro.backend.model.entity.SalesInvoice;
import com.fontaneriaxinarro.backend.model.entity.SalesInvoiceLine;
import com.fontaneriaxinarro.backend.model.entity.SalesInvoicePayment;
import com.fontaneriaxinarro.backend.model.enums.InvoiceChangeKind;
import com.fontaneriaxinarro.backend.model.enums.InvoiceStatus;
import com.fontaneriaxinarro.backend.model.enums.PaymentOption;
import com.fontaneriaxinarro.backend.repository.ICustomerRepository;
import com.fontaneriaxinarro.backend.repository.IItemRepository;
import com.fontaneriaxinarro.backend.repository.ISalesInvoiceRepository;
import com.fontaneriaxinarro.backend.security.CurrentUserProvider;

@Service
public class SalesInvoiceService {

    private final ISalesInvoiceRepository salesInvoiceRepository;
    private final ICustomerRepository customerRepository;
    private final IItemRepository itemRepository;
    private final CurrentUserProvider currentUserProvider;
    private final InvoiceNumberService invoiceNumberService;
    private final SalesInvoiceChangeService salesInvoiceChangeService;
    private final IssuerSnapshotService issuerSnapshotService;

    public SalesInvoiceService(ISalesInvoiceRepository salesInvoiceRepository,
            ICustomerRepository customerRepository,
            IItemRepository itemRepository,
            CurrentUserProvider currentUserProvider,
            InvoiceNumberService invoiceNumberService,
            SalesInvoiceChangeService salesInvoiceChangeService,
            IssuerSnapshotService issuerSnapshotService) {

        this.salesInvoiceRepository = salesInvoiceRepository;
        this.customerRepository = customerRepository;
        this.itemRepository = itemRepository;
        this.currentUserProvider = currentUserProvider;
        this.invoiceNumberService = invoiceNumberService;
        this.salesInvoiceChangeService = salesInvoiceChangeService;
        this.issuerSnapshotService = issuerSnapshotService;
    }

    public List<SalesInvoiceSummaryDTO> findAll() {
        return salesInvoiceRepository.findAll().stream()
                .map(this::convertToSummaryDTO)
                .toList();
    }

    public SalesInvoiceDTO findById(Long id) {
        SalesInvoice salesInvoice = salesInvoiceRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("SalesInvoice not found: " + id));

        return convertToDTO(salesInvoice);
    }

    public SalesInvoiceDTO createDraft(CreateSalesInvoiceRequestDTO request) {
        SalesInvoice salesInvoice = new SalesInvoice();
        salesInvoice.setStatus(InvoiceStatus.DRAFT);
        salesInvoice.setCreatedAt(LocalDate.now());
        salesInvoice.setCreatedBy(currentUserProvider.getCurrentUser());

        applyRequest(salesInvoice, request);

        return convertToDTO(salesInvoiceRepository.save(salesInvoice));
    }

    /**
     * Sustituye el contenido de una factura (cliente, plazo, referencia, notas y todas las líneas)
     * por el de la petición. Conserva su id, su número, su fecha y quién la creó.
     * - Un borrador se edita libremente.
     * - Una factura emitida y pendiente de pago también, pero exige un motivo y deja registro del cambio.
     * - Una pagada o anulada no se puede editar.
     */
    @Transactional
    public SalesInvoiceDTO update(Long id, CreateSalesInvoiceRequestDTO request) {
        SalesInvoice salesInvoice = salesInvoiceRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("SalesInvoice not found: " + id));

        // Una rectificativa se genera a partir de la original y no se toca: si hay un error, se rectifica
        // la original de nuevo con otra factura, no se edita esta.
        if (salesInvoice.getRectifiedInvoice() != null) {
            throw new IllegalArgumentException("Una factura rectificativa no se puede editar");
        }

        return switch (salesInvoice.getStatus()) {
            case DRAFT -> updateDraft(salesInvoice, request);
            case PENDING -> updateIssued(salesInvoice, request);
            default -> throw new IllegalArgumentException("No se puede editar una factura pagada o anulada");
        };
    }

    public List<SalesInvoiceChangeDTO> findChanges(Long id) {
        if (!salesInvoiceRepository.existsById(id)) {
            throw new ResourceNotFoundException("SalesInvoice not found: " + id);
        }

        return salesInvoiceChangeService.findBySalesInvoice(id);
    }

    private SalesInvoiceDTO updateDraft(SalesInvoice salesInvoice, CreateSalesInvoiceRequestDTO request) {
        // orphanRemoval borra de la base de datos las líneas antiguas al vaciar la lista.
        salesInvoice.getLines().clear();

        applyRequest(salesInvoice, request);

        return convertToDTO(salesInvoiceRepository.save(salesInvoice));
    }

    private SalesInvoiceDTO updateIssued(SalesInvoice salesInvoice, CreateSalesInvoiceRequestDTO request) {
        String reason = request.reason() == null ? "" : request.reason().trim();

        if (reason.isEmpty()) {
            throw new IllegalArgumentException("Indica el motivo del cambio");
        }

        // Si ya se ha cobrado algo, cambiar los importes dejaría los pagos sin cuadrar: ahí corresponde
        // una factura rectificativa.
        if (salesInvoice.getPayments().stream().anyMatch(SalesInvoicePayment::isPaid)) {
            throw new IllegalArgumentException(
                    "No se puede editar una factura con pagos registrados. Crea una factura rectificativa");
        }

        SalesInvoiceDTO before = convertToDTO(salesInvoice);

        salesInvoice.getLines().clear();
        applyRequest(salesInvoice, request);

        // El único vencimiento se recalcula con el nuevo total y el nuevo plazo de pago.
        salesInvoice.getPayments().clear();
        salesInvoice.getPayments().add(buildPayment(salesInvoice, salesInvoice.getIssueDate()));

        SalesInvoice saved = salesInvoiceRepository.save(salesInvoice);
        SalesInvoiceDTO after = convertToDTO(saved);

        salesInvoiceChangeService.record(saved, before, after, reason);

        return after;
    }

    // Crea el vencimiento de una factura: el total completo, a la fecha de emisión más los días del plazo.
    private SalesInvoicePayment buildPayment(SalesInvoice salesInvoice, LocalDate issueDate) {
        int termDays = salesInvoice.getPaymentTerm() != null ? salesInvoice.getPaymentTerm().getDays() : 0;

        SalesInvoicePayment payment = new SalesInvoicePayment();
        payment.setSalesInvoice(salesInvoice);
        payment.setDueDate(issueDate.plusDays(termDays));
        payment.setAmount(salesInvoice.getTotal());
        payment.setPaid(false);

        return payment;
    }

    // Rellena los datos de la factura y sus líneas, y calcula los importes siempre en el servidor.
    private void applyRequest(SalesInvoice salesInvoice, CreateSalesInvoiceRequestDTO request) {
        Customer customer = customerRepository.findById(request.customerId())
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found: " + request.customerId()));

        String reference = request.reference() == null ? null : request.reference().trim();

        Long previousCustomerId = salesInvoice.getCustomer() != null ? salesInvoice.getCustomer().getId() : null;

        salesInvoice.setCustomer(customer);
        updateRecipient(salesInvoice, customer, request.billingAddressId(), previousCustomerId);
        salesInvoice.setPaymentTerm(request.paymentTerm());
        salesInvoice.setReference(reference == null || reference.isEmpty() ? null : reference);
        salesInvoice.setNotes(request.notes());

        String workDescription = request.workDescription() == null ? null : request.workDescription().strip();
        salesInvoice.setWorkDescription(workDescription == null || workDescription.isEmpty() ? null : workDescription);

        BigDecimal subtotal = BigDecimal.ZERO;
        BigDecimal ivaAmount = BigDecimal.ZERO;

        for (CreateInvoiceLineRequestDTO lineRequest : request.invoiceLines()) {
            Item item = itemRepository.findById(lineRequest.itemId())
                    .orElseThrow(() -> new ResourceNotFoundException("Item not found: " + lineRequest.itemId()));

            SalesInvoiceLine line = new SalesInvoiceLine();
            line.setSalesInvoice(salesInvoice);
            line.setItem(item);
            line.setDescription(lineRequest.description() != null ? lineRequest.description() : item.getName());
            line.setQuantity(lineRequest.quantity());
            BigDecimal unitPrice = lineRequest.unitPrice() != null ? lineRequest.unitPrice() : item.getPrice();
            line.setUnitPrice(unitPrice);
            line.setIvaType(lineRequest.ivaType());

            BigDecimal lineSubtotal = unitPrice
                    .multiply(BigDecimal.valueOf(lineRequest.quantity()))
                    .setScale(2, RoundingMode.HALF_UP);
            line.setSubtotal(lineSubtotal);

            salesInvoice.getLines().add(line);

            BigDecimal lineIva = lineSubtotal
                    .multiply(lineRequest.ivaType().getPorcentaje())
                    .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);

            subtotal = subtotal.add(lineSubtotal);
            ivaAmount = ivaAmount.add(lineIva);

        }

        salesInvoice.setSubtotal(subtotal);
        salesInvoice.setIvaAmount(ivaAmount);
        salesInvoice.setTotal(subtotal.add(ivaAmount));
    }

    /**
     * Guarda en la factura los datos del destinatario que se imprimirán. En un borrador se refrescan siempre; en una
     * factura ya emitida solo si se cambia de cliente o de dirección (y entonces el cambio queda en el historial),
     * de modo que editar después al cliente no altera lo que ya se facturó.
     */
    private void updateRecipient(SalesInvoice invoice, Customer customer, Long requestedAddressId,
            Long previousCustomerId) {
        boolean frozen = invoice.getStatus() != InvoiceStatus.DRAFT && invoice.getBillingName() != null;
        boolean customerChanged = previousCustomerId != null && !previousCustomerId.equals(customer.getId());
        boolean addressChanged = requestedAddressId != null
                && !requestedAddressId.equals(invoice.getBillingAddressId());

        if (frozen && !customerChanged && !addressChanged) {
            return;
        }

        takeRecipientSnapshot(invoice, customer, requestedAddressId, false);
    }

    /**
     * Copia a la factura el nombre, el NIF y la dirección del cliente. Si no se indica dirección, la primera del
     * cliente (si tiene). keepAddressIfMissing: si la dirección pedida ya no existe, se conserva la que tenía la
     * factura en vez de dar error (al emitir un borrador cuya dirección se borró entretanto).
     */
    private void takeRecipientSnapshot(SalesInvoice invoice, Customer customer, Long addressId,
            boolean keepAddressIfMissing) {
        invoice.setBillingName(fullName(customer));
        invoice.setBillingTaxId(customer.getDniCif());

        Address address;

        if (addressId != null) {
            address = customer.getAddresses().stream()
                    .filter(candidate -> addressId.equals(candidate.getId()))
                    .findFirst()
                    .orElse(null);

            if (address == null) {
                if (keepAddressIfMissing) {
                    return;
                }

                throw new IllegalArgumentException("La dirección elegida no pertenece al cliente");
            }
        } else {
            address = customer.getAddresses().stream()
                    .min(Comparator.comparing(Address::getId))
                    .orElse(null);
        }

        invoice.setBillingAddressId(address != null ? address.getId() : null);
        invoice.setBillingStreet(address != null ? address.getStreet() : null);
        invoice.setBillingPostalCode(address != null ? address.getPostalCode() : null);
        invoice.setBillingTown(address != null ? address.getTown() : null);
        invoice.setBillingProvince(address != null ? address.getProvince() : null);
    }

    private String fullName(Customer customer) {
        return customer.getSurname() == null || customer.getSurname().isBlank()
                ? customer.getName()
                : customer.getName() + " " + customer.getSurname();
    }

    public void deleteSalesInvoice(Long id) {
        SalesInvoice salesInvoice = salesInvoiceRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("SalesInvoice not found: " + id));

        if (salesInvoice.getStatus() != InvoiceStatus.DRAFT) {
            throw new IllegalArgumentException("Solo se pueden borrar facturas en borrador");
        }

        salesInvoiceRepository.deleteById(id);
    }

    /**
     * Emite una factura en borrador: le asigna el siguiente número correlativo, fija la fecha de
     * emisión en hoy, la pasa a PENDING y crea su primer vencimiento según el plazo de pago.
     * Todo ocurre en una sola transacción: o se hace entero o no se hace nada (y no se pierde número).
     */
    @Transactional
    public SalesInvoiceDTO issue(Long id) {
        SalesInvoice salesInvoice = salesInvoiceRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("SalesInvoice not found: " + id));

        if (salesInvoice.getStatus() != InvoiceStatus.DRAFT) {
            throw new IllegalArgumentException("Solo se pueden emitir facturas en borrador");
        }

        if (salesInvoice.getLines().isEmpty()) {
            throw new IllegalArgumentException("No se puede emitir una factura sin líneas");
        }

        LocalDate today = LocalDate.now();

        salesInvoice.setNumber(invoiceNumberService.nextNumber(today.getYear()));
        salesInvoice.setIssueDate(today);
        salesInvoice.setStatus(InvoiceStatus.PENDING);

        // Al emitir se fijan los datos del destinatario y los de la empresa tal como están hoy.
        takeRecipientSnapshot(salesInvoice, salesInvoice.getCustomer(), salesInvoice.getBillingAddressId(), true);
        salesInvoice.setIssuer(issuerSnapshotService.currentSnapshot().orElse(null));

        salesInvoice.getPayments().add(buildPayment(salesInvoice, today));

        return convertToDTO(salesInvoiceRepository.save(salesInvoice));
    }

    /**
     * Rectifica una factura por completo: emite una factura rectificativa con los mismos datos y las
     * cantidades e importes en negativo (así sus totales compensan exactamente a la original), y marca la
     * original como anulada. Si hay que volver a facturar, se crea después una factura nueva y correcta.
     *
     * Todo ocurre en una sola transacción: la rectificativa, su número de la serie R-, la anulación de la
     * original y la nota en su historial se confirman juntos o no se confirma nada.
     */
    @Transactional
    public SalesInvoiceDTO rectify(Long id, String reasonText) {
        SalesInvoice original = salesInvoiceRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("SalesInvoice not found: " + id));

        String reason = reasonText == null ? "" : reasonText.trim();

        if (reason.isEmpty()) {
            throw new IllegalArgumentException("Indica el motivo de la rectificación");
        }

        if (original.getRectifiedInvoice() != null) {
            throw new IllegalArgumentException("Una factura rectificativa no se puede rectificar");
        }

        if (original.getStatus() != InvoiceStatus.PENDING && original.getStatus() != InvoiceStatus.PAID) {
            throw new IllegalArgumentException("Solo se pueden rectificar facturas emitidas que no estén anuladas");
        }

        LocalDate today = LocalDate.now();

        SalesInvoice rectification = new SalesInvoice();
        rectification.setRectifiedInvoice(original);
        rectification.setRectificationReason(reason);
        rectification.setCustomer(original.getCustomer());
        // Es un documento que se emite hoy: lleva los datos actuales de la empresa.
        rectification.setIssuer(issuerSnapshotService.currentSnapshot().orElse(null));
        // La rectificativa lleva el mismo destinatario que la factura que anula.
        if (original.getBillingName() != null) {
            rectification.setBillingName(original.getBillingName());
            rectification.setBillingTaxId(original.getBillingTaxId());
            rectification.setBillingAddressId(original.getBillingAddressId());
            rectification.setBillingStreet(original.getBillingStreet());
            rectification.setBillingPostalCode(original.getBillingPostalCode());
            rectification.setBillingTown(original.getBillingTown());
            rectification.setBillingProvince(original.getBillingProvince());
        } else {
            takeRecipientSnapshot(rectification, original.getCustomer(), null, false);
        }
        rectification.setPaymentTerm(original.getPaymentTerm());
        rectification.setReference(original.getReference());
        rectification.setWorkDescription(original.getWorkDescription());
        rectification.setNotes(original.getNotes());
        rectification.setCreatedAt(today);
        rectification.setIssueDate(today);
        // No genera vencimientos: compensa a la original y no hay nada que cobrar, así que nace pagada.
        rectification.setStatus(InvoiceStatus.PAID);
        rectification.setCreatedBy(currentUserProvider.getCurrentUser());
        rectification.setNumber(invoiceNumberService.nextRectificationNumber(today.getYear()));

        for (SalesInvoiceLine originalLine : original.getLines()) {
            SalesInvoiceLine line = new SalesInvoiceLine();
            line.setSalesInvoice(rectification);
            line.setItem(originalLine.getItem());
            line.setDescription(originalLine.getDescription());
            line.setQuantity(-originalLine.getQuantity());
            line.setUnitPrice(originalLine.getUnitPrice());
            line.setIvaType(originalLine.getIvaType());
            line.setSubtotal(originalLine.getSubtotal().negate());
            rectification.getLines().add(line);
        }

        rectification.setSubtotal(original.getSubtotal().negate());
        rectification.setIvaAmount(original.getIvaAmount().negate());
        rectification.setTotal(original.getTotal().negate());

        original.setStatus(InvoiceStatus.CANCELLED);

        SalesInvoice saved = salesInvoiceRepository.save(rectification);
        salesInvoiceRepository.save(original);

        salesInvoiceChangeService.recordNote(original, InvoiceChangeKind.CHANGE, reason,
                "Factura anulada por la factura rectificativa " + saved.getNumber());

        return convertToDTO(saved);
    }

    /**
     * Registra el cobro de un vencimiento. Si el importe cobrado es menor que el del vencimiento
     * (entrega a cuenta), este se divide en dos: la parte cobrada y la parte que queda pendiente,
     * con el mismo vencimiento. Cuando todo está cobrado, la factura pasa a PAGADA.
     * Queda anotado en el historial de la factura.
     */
    @Transactional
    public SalesInvoiceDTO registerPayment(Long invoiceId, Long paymentId, RegisterPaymentRequestDTO request) {
        SalesInvoice salesInvoice = findCollectable(invoiceId, InvoiceStatus.PENDING,
                "Solo se pueden registrar cobros en facturas pendientes de pago");
        SalesInvoicePayment payment = findPayment(salesInvoice, paymentId);

        if (payment.isPaid()) {
            throw new IllegalArgumentException("Este vencimiento ya está cobrado");
        }

        if (request.amount() == null || request.amount().signum() <= 0) {
            throw new IllegalArgumentException("El importe cobrado debe ser mayor que cero");
        }

        if (request.method() == null) {
            throw new IllegalArgumentException("Indica la forma de pago");
        }

        BigDecimal amount = request.amount().setScale(2, RoundingMode.HALF_UP);

        if (amount.compareTo(payment.getAmount()) > 0) {
            throw new IllegalArgumentException("El importe cobrado no puede ser mayor que el del vencimiento ("
                    + formatMoney(payment.getAmount()) + ")");
        }

        LocalDate today = LocalDate.now();
        LocalDate paymentDate = request.paymentDate() != null ? request.paymentDate() : today;

        if (paymentDate.isAfter(today)) {
            throw new IllegalArgumentException("La fecha de cobro no puede ser futura");
        }

        BigDecimal remaining = payment.getAmount().subtract(amount);

        if (remaining.signum() > 0) {
            SalesInvoicePayment rest = new SalesInvoicePayment();
            rest.setSalesInvoice(salesInvoice);
            rest.setDueDate(payment.getDueDate());
            rest.setAmount(remaining);
            rest.setPaid(false);
            salesInvoice.getPayments().add(rest);
        }

        payment.setAmount(amount);
        payment.setPaid(true);
        payment.setPaymentDate(paymentDate);
        payment.setMethod(request.method());

        refreshStatus(salesInvoice);

        SalesInvoice saved = salesInvoiceRepository.save(salesInvoice);

        String summary = "Cobrados " + formatMoney(amount) + " (" + methodLabel(request.method()) + ") el "
                + paymentDate + (remaining.signum() > 0 ? ". Queda pendiente " + formatMoney(remaining) : "");
        salesInvoiceChangeService.recordNote(saved, InvoiceChangeKind.PAYMENT, "Cobro registrado", summary);

        return convertToDTO(saved);
    }

    /**
     * Deshace un cobro registrado por error: el vencimiento vuelve a estar pendiente (se junta con otro
     * pendiente del mismo día, si lo hay) y la factura, si estaba pagada, vuelve a pendiente.
     * Exige un motivo y queda anotado en el historial.
     */
    @Transactional
    public SalesInvoiceDTO undoPayment(Long invoiceId, Long paymentId, String reasonText) {
        SalesInvoice salesInvoice = findCollectable(invoiceId, null,
                "Solo se pueden deshacer cobros en facturas emitidas que no estén anuladas");
        SalesInvoicePayment payment = findPayment(salesInvoice, paymentId);

        String reason = reasonText == null ? "" : reasonText.trim();

        if (reason.isEmpty()) {
            throw new IllegalArgumentException("Indica el motivo para deshacer el cobro");
        }

        if (!payment.isPaid()) {
            throw new IllegalArgumentException("Este vencimiento no está cobrado");
        }

        String summary = "Cobro deshecho: " + formatMoney(payment.getAmount()) + " ("
                + methodLabel(payment.getMethod()) + ") del " + payment.getPaymentDate();

        payment.setPaid(false);
        payment.setPaymentDate(null);
        payment.setMethod(null);

        SalesInvoicePayment samePending = salesInvoice.getPayments().stream()
                .filter(other -> other != payment && !other.isPaid()
                        && other.getDueDate().equals(payment.getDueDate()))
                .findFirst()
                .orElse(null);

        if (samePending != null) {
            samePending.setAmount(samePending.getAmount().add(payment.getAmount()));
            // orphanRemoval borra la fila al sacarla de la lista.
            salesInvoice.getPayments().remove(payment);
        }

        refreshStatus(salesInvoice);

        SalesInvoice saved = salesInvoiceRepository.save(salesInvoice);
        salesInvoiceChangeService.recordNote(saved, InvoiceChangeKind.PAYMENT_UNDO, reason, summary);

        return convertToDTO(saved);
    }

    // Carga la factura y comprueba que admite movimientos de cobro: emitida y no anulada.
    // Si requiredStatus no es null, además debe estar exactamente en ese estado.
    private SalesInvoice findCollectable(Long invoiceId, InvoiceStatus requiredStatus, String errorMessage) {
        SalesInvoice salesInvoice = salesInvoiceRepository.findById(invoiceId)
                .orElseThrow(() -> new ResourceNotFoundException("SalesInvoice not found: " + invoiceId));

        InvoiceStatus status = salesInvoice.getStatus();
        boolean valid = requiredStatus != null
                ? status == requiredStatus
                : status == InvoiceStatus.PENDING || status == InvoiceStatus.PAID;

        if (!valid) {
            throw new IllegalArgumentException(errorMessage);
        }

        return salesInvoice;
    }

    private SalesInvoicePayment findPayment(SalesInvoice salesInvoice, Long paymentId) {
        return salesInvoice.getPayments().stream()
                .filter(payment -> payment.getId().equals(paymentId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found: " + paymentId));
    }

    // La factura está pagada si no queda ningún vencimiento pendiente.
    private void refreshStatus(SalesInvoice salesInvoice) {
        boolean allPaid = salesInvoice.getPayments().stream().allMatch(SalesInvoicePayment::isPaid);

        salesInvoice.setStatus(allPaid ? InvoiceStatus.PAID : InvoiceStatus.PENDING);
    }

    private String formatMoney(BigDecimal value) {
        return String.format(Locale.of("es", "ES"), "%.2f €", value);
    }

    private String methodLabel(PaymentOption method) {
        if (method == null) {
            return "forma de pago no indicada";
        }

        return switch (method) {
            case TRANSFER -> "transferencia";
            case BIZUM -> "Bizum";
            case DIRECT_DEBIT -> "domiciliación";
            case CASH -> "efectivo";
        };
    }

    private SalesInvoiceDTO convertToDTO(SalesInvoice salesInvoice) {
        List<InvoiceLineDTO> lineDTOs = salesInvoice.getLines().stream()
                .map(this::convertLineToDTO)
                .toList();

        List<InvoicePaymentDTO> paymentDTOs = salesInvoice.getPayments().stream()
                .sorted(Comparator.comparing(SalesInvoicePayment::getDueDate)
                        .thenComparing(SalesInvoicePayment::getId, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(this::convertPaymentToDTO)
                .toList();

        SalesInvoice rectified = salesInvoice.getRectifiedInvoice();
        SalesInvoice rectifiedBy = salesInvoice.getId() == null
                ? null
                : salesInvoiceRepository.findByRectifiedInvoiceId(salesInvoice.getId()).orElse(null);

        return new SalesInvoiceDTO(
                salesInvoice.getId(),
                salesInvoice.getNumber(),
                salesInvoice.getReference(),
                salesInvoice.getCreatedAt(),
                salesInvoice.getIssueDate(),
                salesInvoice.getInvoiceFilePath(),
                salesInvoice.getPaymentTerm(),
                salesInvoice.getSubtotal(),
                salesInvoice.getIvaAmount(),
                salesInvoice.getTotal(),
                salesInvoice.getStatus(),
                salesInvoice.getNotes(),
                salesInvoice.getCustomer().getId(),
                salesInvoice.getCustomer().getName(),
                salesInvoice.getCustomer().getSurname(),
                lineDTOs,
                paymentDTOs,
                salesInvoice.getCreatedBy().getId(),
                salesInvoice.getCreatedBy().getUsername(),
                salesInvoice.getWorkDescription(),
                rectified != null ? rectified.getId() : null,
                rectified != null ? rectified.getNumber() : null,
                salesInvoice.getRectificationReason(),
                rectifiedBy != null ? rectifiedBy.getId() : null,
                rectifiedBy != null ? rectifiedBy.getNumber() : null,
                salesInvoice.getBillingName(),
                salesInvoice.getBillingTaxId(),
                salesInvoice.getBillingAddressId(),
                salesInvoice.getBillingStreet(),
                salesInvoice.getBillingPostalCode(),
                salesInvoice.getBillingTown(),
                salesInvoice.getBillingProvince());
    }

    private SalesInvoiceSummaryDTO convertToSummaryDTO(SalesInvoice salesInvoice) {
        // Lo pendiente de cobro solo tiene sentido en una factura emitida y no anulada.
        boolean collectable = salesInvoice.getStatus() == InvoiceStatus.PENDING
                || salesInvoice.getStatus() == InvoiceStatus.PAID;

        List<SalesInvoicePayment> unpaid = salesInvoice.getPayments().stream()
                .filter(payment -> !payment.isPaid())
                .toList();

        BigDecimal pendingAmount = collectable
                ? unpaid.stream().map(SalesInvoicePayment::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add)
                : null;
        LocalDate nextDueDate = unpaid.stream()
                .map(SalesInvoicePayment::getDueDate)
                .min(Comparator.naturalOrder())
                .orElse(null);

        return new SalesInvoiceSummaryDTO(
                salesInvoice.getId(),
                salesInvoice.getNumber(),
                salesInvoice.getReference(),
                salesInvoice.getCreatedAt(),
                salesInvoice.getIssueDate(),
                salesInvoice.getTotal(),
                salesInvoice.getStatus(),
                salesInvoice.getCustomer().getId(),
                salesInvoice.getCustomer().getName(),
                salesInvoice.getCustomer().getSurname(),
                salesInvoice.getCreatedBy().getId(),
                salesInvoice.getCreatedBy().getUsername(),
                salesInvoice.getRectifiedInvoice() != null ? salesInvoice.getRectifiedInvoice().getNumber() : null,
                pendingAmount,
                nextDueDate,
                salesInvoice.getPaymentTerm());
    }

    private InvoiceLineDTO convertLineToDTO(SalesInvoiceLine line) {
        return new InvoiceLineDTO(
                line.getId(),
                line.getItem() != null ? line.getItem().getId() : null,
                line.getItem() != null ? line.getItem().getName() : null,
                line.getDescription(),
                line.getQuantity(),
                line.getUnitPrice(),
                line.getIvaType(),
                line.getSubtotal());
    }

    private InvoicePaymentDTO convertPaymentToDTO(SalesInvoicePayment payment) {
        return new InvoicePaymentDTO(
                payment.getId(),
                payment.getDueDate(),
                payment.getAmount(),
                payment.isPaid(),
                payment.getPaymentDate(),
                payment.getReceiptFilePath(),
                payment.getMethod());
    }

}
