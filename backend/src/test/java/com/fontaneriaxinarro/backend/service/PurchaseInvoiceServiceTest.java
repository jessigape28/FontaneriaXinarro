package com.fontaneriaxinarro.backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.fontaneriaxinarro.backend.model.dto.CreateInvoiceLineRequestDTO;
import com.fontaneriaxinarro.backend.model.dto.CreatePurchaseInvoiceRequestDTO;
import com.fontaneriaxinarro.backend.model.dto.CreatePurchaseInvoiceRequestDTO.Installment;
import com.fontaneriaxinarro.backend.model.dto.InvoicePaymentDTO;
import com.fontaneriaxinarro.backend.model.dto.PurchaseInvoiceDTO;
import com.fontaneriaxinarro.backend.model.dto.RegisterPaymentRequestDTO;
import com.fontaneriaxinarro.backend.model.entity.Item;
import com.fontaneriaxinarro.backend.model.entity.Supplier;
import com.fontaneriaxinarro.backend.model.enums.InvoiceStatus;
import com.fontaneriaxinarro.backend.model.enums.IvaType;
import com.fontaneriaxinarro.backend.model.enums.PaymentOption;
import com.fontaneriaxinarro.backend.model.enums.PaymentTerm;
import com.fontaneriaxinarro.backend.support.IntegrationTest;

/** Reglas de negocio de las facturas de compra: número por proveedor, vencimientos, líneas y pagos. */
class PurchaseInvoiceServiceTest extends IntegrationTest {

    private static final LocalDate INVOICE_DATE = LocalDate.now().minusDays(10);

    @Autowired
    private PurchaseInvoiceService purchaseInvoiceService;

    private CreateInvoiceLineRequestDTO freeLine(String description, int quantity, String unitPrice, IvaType iva) {
        return new CreateInvoiceLineRequestDTO(null, description, quantity,
                unitPrice == null ? null : new BigDecimal(unitPrice), iva);
    }

    // Factura de 100 € + 21 % = 121 €, sin vencimientos manuales.
    private CreatePurchaseInvoiceRequestDTO request(Supplier supplier, String number) {
        return new CreatePurchaseInvoiceRequestDTO(supplier.getId(), number, INVOICE_DATE, PaymentTerm.NET_30, null,
                List.of(freeLine("Material", 1, "100.00", IvaType.GENERAL_21)), null);
    }

    private PurchaseInvoiceDTO create(Supplier supplier, String number) {
        return purchaseInvoiceService.createPurchaseInvoice(request(supplier, number));
    }

    private RegisterPaymentRequestDTO payment(String amount) {
        return new RegisterPaymentRequestDTO(new BigDecimal(amount), null, PaymentOption.TRANSFER);
    }

    @Nested
    @DisplayName("Número de factura del proveedor")
    class InvoiceNumber {

        @Test
        @DisplayName("proveedores distintos pueden repetir el mismo número")
        void sameNumberDifferentSuppliers() {
            PurchaseInvoiceDTO first = create(newSupplier(), "2026/001");
            PurchaseInvoiceDTO second = create(newSupplier(), "2026/001");

            assertThat(first.number()).isEqualTo(second.number());
            assertThat(first.id()).isNotEqualTo(second.id());
        }

        @Test
        @DisplayName("un mismo proveedor no puede repetir número, sin distinguir mayúsculas")
        void sameSupplierCannotRepeat() {
            Supplier supplier = newSupplier();
            create(supplier, "AB-100");

            assertThatThrownBy(() -> create(supplier, "ab-100"))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Ya existe una factura de este proveedor");
        }

        @Test
        @DisplayName("al editar, puede conservar su propio número pero no tomar el de otra factura")
        void editingKeepsOwnNumber() {
            Supplier supplier = newSupplier();
            PurchaseInvoiceDTO first = create(supplier, "A-1");
            create(supplier, "A-2");

            assertThat(purchaseInvoiceService.update(first.id(), request(supplier, "A-1")).number()).isEqualTo("A-1");

            assertThatThrownBy(() -> purchaseInvoiceService.update(first.id(), request(supplier, "A-2")))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Ya existe");
        }

        @Test
        @DisplayName("el número es obligatorio y la fecha no puede ser futura")
        void numberAndDateValidation() {
            Supplier supplier = newSupplier();

            assertThatThrownBy(() -> create(supplier, "  "))
                    .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("número");

            CreatePurchaseInvoiceRequestDTO future = new CreatePurchaseInvoiceRequestDTO(supplier.getId(), "F-1",
                    LocalDate.now().plusDays(1), PaymentTerm.CASH, null,
                    List.of(freeLine("Material", 1, "1.00", IvaType.EXEMPT)), null);
            assertThatThrownBy(() -> purchaseInvoiceService.createPurchaseInvoice(future))
                    .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("futura");
        }
    }

    @Nested
    @DisplayName("Líneas e importes")
    class Lines {

        @Test
        @DisplayName("calcula base, IVA y total con tipos de IVA distintos")
        void totals() {
            Supplier supplier = newSupplier();
            CreatePurchaseInvoiceRequestDTO request = new CreatePurchaseInvoiceRequestDTO(supplier.getId(), "T-1",
                    INVOICE_DATE, PaymentTerm.CASH, null, List.of(
                            freeLine("Tubo", 2, "50.00", IvaType.GENERAL_21),
                            freeLine("Aislante", 1, "30.00", IvaType.REDUCED_10),
                            freeLine("Exento", 1, "10.00", IvaType.EXEMPT)), null);

            PurchaseInvoiceDTO invoice = purchaseInvoiceService.createPurchaseInvoice(request);

            assertThat(invoice.subtotal()).isEqualByComparingTo("140.00");
            assertThat(invoice.ivaAmount()).isEqualByComparingTo("24.00");
            assertThat(invoice.total()).isEqualByComparingTo("164.00");
            assertThat(invoice.status()).isEqualTo(InvoiceStatus.PENDING);
        }

        @Test
        @DisplayName("el artículo es opcional, pero sin él hace falta descripción y precio")
        void itemIsOptional() {
            Supplier supplier = newSupplier();
            Item item = newItem("12.50");

            CreatePurchaseInvoiceRequestDTO withItem = new CreatePurchaseInvoiceRequestDTO(supplier.getId(), "I-1",
                    INVOICE_DATE, PaymentTerm.CASH, null,
                    List.of(new CreateInvoiceLineRequestDTO(item.getId(), null, 2, null, IvaType.EXEMPT)), null);
            // Con artículo y sin precio, usa el del catálogo.
            assertThat(purchaseInvoiceService.createPurchaseInvoice(withItem).total()).isEqualByComparingTo("25.00");

            assertThatThrownBy(() -> purchaseInvoiceService.createPurchaseInvoice(
                    new CreatePurchaseInvoiceRequestDTO(supplier.getId(), "I-2", INVOICE_DATE, PaymentTerm.CASH, null,
                            List.of(freeLine(null, 1, "5.00", IvaType.EXEMPT)), null)))
                    .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("artículo o una descripción");

            assertThatThrownBy(() -> purchaseInvoiceService.createPurchaseInvoice(
                    new CreatePurchaseInvoiceRequestDTO(supplier.getId(), "I-3", INVOICE_DATE, PaymentTerm.CASH, null,
                            List.of(freeLine("Sin precio", 1, null, IvaType.EXEMPT)), null)))
                    .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("precio");
        }

        @Test
        @DisplayName("hace falta al menos una línea y cantidades mayores que cero")
        void linesValidation() {
            Supplier supplier = newSupplier();

            assertThatThrownBy(() -> purchaseInvoiceService.createPurchaseInvoice(
                    new CreatePurchaseInvoiceRequestDTO(supplier.getId(), "L-1", INVOICE_DATE, PaymentTerm.CASH,
                            null, List.of(), null)))
                    .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("al menos una línea");

            assertThatThrownBy(() -> purchaseInvoiceService.createPurchaseInvoice(
                    new CreatePurchaseInvoiceRequestDTO(supplier.getId(), "L-2", INVOICE_DATE, PaymentTerm.CASH,
                            null, List.of(freeLine("Cero", 0, "5.00", IvaType.EXEMPT)), null)))
                    .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("cantidad");
        }
    }

    @Nested
    @DisplayName("Vencimientos")
    class Installments {

        @Test
        @DisplayName("sin vencimientos manuales, crea uno por el total según el plazo")
        void singleDefaultPayment() {
            PurchaseInvoiceDTO invoice = create(newSupplier(), "V-1");

            assertThat(invoice.payments()).hasSize(1);
            assertThat(invoice.payments().get(0).amount()).isEqualByComparingTo("121.00");
            assertThat(invoice.payments().get(0).dueDate()).isEqualTo(INVOICE_DATE.plusDays(30));
        }

        @Test
        @DisplayName("acepta vencimientos manuales que sumen exactamente el total")
        void manualInstallments() {
            Supplier supplier = newSupplier();
            CreatePurchaseInvoiceRequestDTO request = new CreatePurchaseInvoiceRequestDTO(supplier.getId(), "V-2",
                    INVOICE_DATE, PaymentTerm.NET_30, null,
                    List.of(freeLine("Material", 1, "100.00", IvaType.GENERAL_21)),
                    List.of(new Installment(INVOICE_DATE.plusDays(30), new BigDecimal("60.50")),
                            new Installment(INVOICE_DATE.plusDays(60), new BigDecimal("60.50"))));

            PurchaseInvoiceDTO invoice = purchaseInvoiceService.createPurchaseInvoice(request);

            assertThat(invoice.payments()).hasSize(2);
            assertThat(invoice.payments().get(0).dueDate()).isEqualTo(INVOICE_DATE.plusDays(30));
            assertThat(invoice.payments().get(1).dueDate()).isEqualTo(INVOICE_DATE.plusDays(60));
        }

        @Test
        @DisplayName("rechaza vencimientos que no suman el total, anteriores a la factura o sin importe")
        void invalidInstallments() {
            Supplier supplier = newSupplier();
            List<CreateInvoiceLineRequestDTO> lines = List.of(freeLine("Material", 1, "100.00", IvaType.GENERAL_21));

            assertThatThrownBy(() -> purchaseInvoiceService.createPurchaseInvoice(
                    new CreatePurchaseInvoiceRequestDTO(supplier.getId(), "X-1", INVOICE_DATE, PaymentTerm.CASH,
                            null, lines, List.of(new Installment(INVOICE_DATE, new BigDecimal("100.00"))))))
                    .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("suman");

            assertThatThrownBy(() -> purchaseInvoiceService.createPurchaseInvoice(
                    new CreatePurchaseInvoiceRequestDTO(supplier.getId(), "X-2", INVOICE_DATE, PaymentTerm.CASH,
                            null, lines, List.of(new Installment(INVOICE_DATE.minusDays(1), new BigDecimal("121.00"))))))
                    .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("anterior");

            assertThatThrownBy(() -> purchaseInvoiceService.createPurchaseInvoice(
                    new CreatePurchaseInvoiceRequestDTO(supplier.getId(), "X-3", INVOICE_DATE, PaymentTerm.CASH,
                            null, lines, List.of(new Installment(INVOICE_DATE, BigDecimal.ZERO)))))
                    .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("mayor que cero");
        }

        @Test
        @DisplayName("al editar se recalculan los vencimientos con el nuevo total")
        void editRebuildsPayments() {
            Supplier supplier = newSupplier();
            PurchaseInvoiceDTO invoice = create(supplier, "E-1");

            PurchaseInvoiceDTO updated = purchaseInvoiceService.update(invoice.id(),
                    new CreatePurchaseInvoiceRequestDTO(supplier.getId(), "E-1", INVOICE_DATE, PaymentTerm.CASH, null,
                            List.of(freeLine("Material", 1, "200.00", IvaType.EXEMPT)), null));

            assertThat(updated.total()).isEqualByComparingTo("200.00");
            assertThat(updated.payments()).hasSize(1);
            assertThat(updated.payments().get(0).amount()).isEqualByComparingTo("200.00");
            assertThat(updated.payments().get(0).dueDate()).isEqualTo(INVOICE_DATE);
        }
    }

    @Nested
    @DisplayName("Pagos")
    class Payments {

        @Test
        @DisplayName("pagar todo deja la factura pagada; un pago parcial divide el vencimiento")
        void fullAndPartialPayments() {
            Supplier supplier = newSupplier();
            PurchaseInvoiceDTO invoice = create(supplier, "P-1");
            Long paymentId = invoice.payments().get(0).id();

            PurchaseInvoiceDTO partial = purchaseInvoiceService.registerPayment(invoice.id(), paymentId, payment("21.00"));

            assertThat(partial.status()).isEqualTo(InvoiceStatus.PENDING);
            assertThat(partial.payments()).hasSize(2);
            InvoicePaymentDTO pending = partial.payments().stream().filter(p -> !p.paid()).findFirst().orElseThrow();
            assertThat(pending.amount()).isEqualByComparingTo("100.00");
            assertThat(pending.dueDate()).isEqualTo(invoice.payments().get(0).dueDate());

            PurchaseInvoiceDTO paid = purchaseInvoiceService.registerPayment(invoice.id(), pending.id(), payment("100.00"));
            assertThat(paid.status()).isEqualTo(InvoiceStatus.PAID);
            assertThat(paid.payments()).allMatch(InvoicePaymentDTO::paid);
        }

        @Test
        @DisplayName("rechaza importes mayores que el vencimiento, fechas futuras y falta de forma de pago")
        void invalidPayments() {
            PurchaseInvoiceDTO invoice = create(newSupplier(), "P-2");
            Long invoiceId = invoice.id();
            Long paymentId = invoice.payments().get(0).id();

            assertThatThrownBy(() -> purchaseInvoiceService.registerPayment(invoiceId, paymentId, payment("121.01")))
                    .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("mayor");
            assertThatThrownBy(() -> purchaseInvoiceService.registerPayment(invoiceId, paymentId,
                    new RegisterPaymentRequestDTO(new BigDecimal("5"), LocalDate.now().plusDays(1), PaymentOption.CASH)))
                    .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("futura");
            assertThatThrownBy(() -> purchaseInvoiceService.registerPayment(invoiceId, paymentId,
                    new RegisterPaymentRequestDTO(new BigDecimal("5"), null, null)))
                    .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("forma de pago");
        }

        @Test
        @DisplayName("con pagos registrados no se edita ni se borra la factura")
        void lockedWhenPaid() {
            Supplier supplier = newSupplier();
            PurchaseInvoiceDTO invoice = create(supplier, "P-3");
            purchaseInvoiceService.registerPayment(invoice.id(), invoice.payments().get(0).id(), payment("10.00"));

            assertThatThrownBy(() -> purchaseInvoiceService.update(invoice.id(), request(supplier, "P-3")))
                    .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("pagos registrados");
            assertThatThrownBy(() -> purchaseInvoiceService.deletePurchaseInvoice(invoice.id()))
                    .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("pagos registrados");
        }

        @Test
        @DisplayName("deshacer un pago parcial vuelve a juntar el vencimiento y la factura queda pendiente")
        void undoPayment() {
            PurchaseInvoiceDTO invoice = create(newSupplier(), "P-4");
            PurchaseInvoiceDTO partial = purchaseInvoiceService.registerPayment(
                    invoice.id(), invoice.payments().get(0).id(), payment("21.00"));
            InvoicePaymentDTO paid = partial.payments().stream().filter(InvoicePaymentDTO::paid).findFirst().orElseThrow();

            PurchaseInvoiceDTO result = purchaseInvoiceService.undoPayment(invoice.id(), paid.id());

            assertThat(result.status()).isEqualTo(InvoiceStatus.PENDING);
            assertThat(result.payments()).hasSize(1);
            assertThat(result.payments().get(0).amount()).isEqualByComparingTo("121.00");
            assertThat(result.payments().get(0).paid()).isFalse();
        }

        @Test
        @DisplayName("sin pagos registrados se puede borrar")
        void deletableWithoutPayments() {
            PurchaseInvoiceDTO invoice = create(newSupplier(), "P-5");

            purchaseInvoiceService.deletePurchaseInvoice(invoice.id());

            assertThat(purchaseInvoiceService.findAll()).noneMatch(summary -> summary.id().equals(invoice.id()));
        }
    }
}
