package com.fontaneriaxinarro.backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import com.fontaneriaxinarro.backend.exception.ResourceNotFoundException;
import com.fontaneriaxinarro.backend.model.dto.CreateSalesInvoiceRequestDTO;
import com.fontaneriaxinarro.backend.model.dto.InvoicePaymentDTO;
import com.fontaneriaxinarro.backend.model.dto.RegisterPaymentRequestDTO;
import com.fontaneriaxinarro.backend.model.dto.SalesInvoiceChangeDTO;
import com.fontaneriaxinarro.backend.model.dto.SalesInvoiceDTO;
import com.fontaneriaxinarro.backend.model.entity.Customer;
import com.fontaneriaxinarro.backend.model.entity.Item;
import com.fontaneriaxinarro.backend.model.enums.InvoiceChangeKind;
import com.fontaneriaxinarro.backend.model.enums.InvoiceStatus;
import com.fontaneriaxinarro.backend.model.enums.IvaType;
import com.fontaneriaxinarro.backend.model.enums.PaymentOption;
import com.fontaneriaxinarro.backend.model.enums.PaymentTerm;
import com.fontaneriaxinarro.backend.support.IntegrationTest;

/** Reglas de negocio de las facturas de venta: importes, numeración, edición, rectificación y cobros. */
class SalesInvoiceServiceTest extends IntegrationTest {

    private static final int YEAR = LocalDate.now().getYear();

    private RegisterPaymentRequestDTO collection(String amount) {
        return new RegisterPaymentRequestDTO(new BigDecimal(amount), null, PaymentOption.TRANSFER);
    }

    @Nested
    @DisplayName("Cálculo de importes")
    class Amounts {

        @Test
        @DisplayName("suma base e IVA de líneas con distinto tipo de IVA")
        void mixedVat() {
            Customer customer = newCustomer();
            Item item = newItem("1.00");

            SalesInvoiceDTO invoice = draft(customer,
                    line(item, 1, "100.00", IvaType.GENERAL_21),
                    line(item, 1, "50.00", IvaType.REDUCED_10),
                    line(item, 1, "20.00", IvaType.EXEMPT));

            assertThat(invoice.subtotal()).isEqualByComparingTo("170.00");
            assertThat(invoice.ivaAmount()).isEqualByComparingTo("26.00");
            assertThat(invoice.total()).isEqualByComparingTo("196.00");
        }

        @Test
        @DisplayName("redondea el IVA a céntimos (mitad hacia arriba)")
        void roundsVatHalfUp() {
            Customer customer = newCustomer();
            Item item = newItem("1.00");

            // 3 × 3,33 = 9,99; el 21 % es 2,0979 → 2,10
            SalesInvoiceDTO invoice = draft(customer, line(item, 3, "3.33", IvaType.GENERAL_21));

            assertThat(invoice.subtotal()).isEqualByComparingTo("9.99");
            assertThat(invoice.ivaAmount()).isEqualByComparingTo("2.10");
            assertThat(invoice.total()).isEqualByComparingTo("12.09");
        }

        @Test
        @DisplayName("sin precio en la línea usa el precio del artículo")
        void usesCatalogPrice() {
            Customer customer = newCustomer();
            Item item = newItem("40.00");

            SalesInvoiceDTO invoice = draft(customer, line(item, 2, null, IvaType.EXEMPT));

            assertThat(invoice.total()).isEqualByComparingTo("80.00");
        }

        @Test
        @DisplayName("el borrador nace sin número ni fecha de emisión")
        void draftHasNoNumber() {
            SalesInvoiceDTO invoice = draft(newCustomer(), line(newItem("10.00"), 1, null, IvaType.GENERAL_21));

            assertThat(invoice.status()).isEqualTo(InvoiceStatus.DRAFT);
            assertThat(invoice.number()).isNull();
            assertThat(invoice.issueDate()).isNull();
            assertThat(invoice.payments()).isEmpty();
        }
    }

    @Nested
    @DisplayName("Emisión y numeración")
    class Issuing {

        @Test
        @DisplayName("los números son correlativos y sin huecos")
        void correlativeNumbers() {
            Customer customer = newCustomer();

            SalesInvoiceDTO first = issuedInvoice(customer, PaymentTerm.CASH);
            SalesInvoiceDTO second = issuedInvoice(customer, PaymentTerm.CASH);
            SalesInvoiceDTO third = issuedInvoice(customer, PaymentTerm.CASH);

            assertThat(first.number()).isEqualTo("F-" + YEAR + "-0001");
            assertThat(second.number()).isEqualTo("F-" + YEAR + "-0002");
            assertThat(third.number()).isEqualTo("F-" + YEAR + "-0003");
        }

        @Test
        @DisplayName("emitir deja la factura pendiente, con fecha de hoy y un vencimiento por el total")
        void issuedState() {
            SalesInvoiceDTO invoice = issuedInvoice(newCustomer(), PaymentTerm.NET_30);

            assertThat(invoice.status()).isEqualTo(InvoiceStatus.PENDING);
            assertThat(invoice.issueDate()).isEqualTo(LocalDate.now());
            assertThat(invoice.payments()).hasSize(1);

            InvoicePaymentDTO payment = invoice.payments().get(0);
            assertThat(payment.amount()).isEqualByComparingTo(invoice.total());
            assertThat(payment.dueDate()).isEqualTo(LocalDate.now().plusDays(30));
            assertThat(payment.paid()).isFalse();
        }

        @Test
        @DisplayName("al contado vence el mismo día de la emisión")
        void cashDueToday() {
            SalesInvoiceDTO invoice = issuedInvoice(newCustomer(), PaymentTerm.CASH);

            assertThat(invoice.payments().get(0).dueDate()).isEqualTo(LocalDate.now());
        }

        @Test
        @DisplayName("no se puede emitir dos veces la misma factura")
        void cannotIssueTwice() {
            SalesInvoiceDTO invoice = issuedInvoice(newCustomer(), PaymentTerm.CASH);

            assertThatThrownBy(() -> salesInvoiceService.issue(invoice.id()))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("borrador");
        }

        @Test
        @DisplayName("no se puede emitir una factura sin líneas")
        void cannotIssueWithoutLines() {
            SalesInvoiceDTO draft = draft(newCustomer());

            assertThatThrownBy(() -> salesInvoiceService.issue(draft.id()))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("sin líneas");
        }

        @Test
        @DisplayName("una factura inexistente da error de no encontrada")
        void unknownInvoice() {
            assertThatThrownBy(() -> salesInvoiceService.issue(-1L))
                    .isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        @DisplayName("solo se pueden borrar borradores")
        void onlyDraftsCanBeDeleted() {
            Customer customer = newCustomer();
            SalesInvoiceDTO draft = draft(customer, line(newItem("10.00"), 1, null, IvaType.EXEMPT));
            SalesInvoiceDTO issued = issuedInvoice(customer, PaymentTerm.CASH);

            salesInvoiceService.deleteSalesInvoice(draft.id());
            assertThatThrownBy(() -> salesInvoiceService.findById(draft.id()))
                    .isInstanceOf(ResourceNotFoundException.class);

            assertThatThrownBy(() -> salesInvoiceService.deleteSalesInvoice(issued.id()))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("Edición")
    class Editing {

        private CreateSalesInvoiceRequestDTO request(Customer customer, String reason, String unitPrice) {
            Item item = newItem("1.00");

            return new CreateSalesInvoiceRequestDTO(customer.getId(), PaymentTerm.NET_30, "REF-1", null,
                    "Trabajo nuevo", List.of(line(item, 1, unitPrice, IvaType.GENERAL_21)), reason, null);
        }

        @Test
        @DisplayName("un borrador se edita libremente y recalcula los importes")
        void draftIsEditable() {
            Customer customer = newCustomer();
            SalesInvoiceDTO draft = draft(customer, line(newItem("10.00"), 1, null, IvaType.GENERAL_21));

            SalesInvoiceDTO updated = salesInvoiceService.update(draft.id(), request(customer, null, "200.00"));

            assertThat(updated.number()).isNull();
            assertThat(updated.subtotal()).isEqualByComparingTo("200.00");
            assertThat(updated.reference()).isEqualTo("REF-1");
            assertThat(updated.workDescription()).isEqualTo("Trabajo nuevo");
            assertThat(salesInvoiceService.findChanges(draft.id())).isEmpty();
        }

        @Test
        @DisplayName("una factura emitida exige motivo para editarse")
        void issuedNeedsReason() {
            Customer customer = newCustomer();
            SalesInvoiceDTO issued = issuedInvoice(customer, PaymentTerm.CASH);

            assertThatThrownBy(() -> salesInvoiceService.update(issued.id(), request(customer, " ", "5.00")))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("motivo");
        }

        @Test
        @DisplayName("editar una emitida conserva el número, recalcula el vencimiento y deja historial")
        void issuedEditKeepsNumberAndLogsChange() {
            Customer customer = newCustomer();
            SalesInvoiceDTO issued = issuedInvoice(customer, PaymentTerm.CASH);

            SalesInvoiceDTO updated = salesInvoiceService.update(issued.id(),
                    request(customer, "Precio corregido", "300.00"));

            assertThat(updated.number()).isEqualTo(issued.number());
            assertThat(updated.issueDate()).isEqualTo(issued.issueDate());
            assertThat(updated.subtotal()).isEqualByComparingTo("300.00");
            assertThat(updated.payments()).hasSize(1);
            assertThat(updated.payments().get(0).amount()).isEqualByComparingTo(updated.total());
            assertThat(updated.payments().get(0).dueDate()).isEqualTo(issued.issueDate().plusDays(30));

            List<SalesInvoiceChangeDTO> changes = salesInvoiceService.findChanges(issued.id());
            assertThat(changes).hasSize(1);
            assertThat(changes.get(0).reason()).isEqualTo("Precio corregido");
            assertThat(changes.get(0).kind()).isEqualTo(InvoiceChangeKind.CHANGE);
            assertThat(changes.get(0).changedByUsername()).isEqualTo(user.getUsername());
        }

        @Test
        @DisplayName("no se edita una factura con cobros registrados")
        void notEditableWithPayments() {
            Customer customer = newCustomer();
            SalesInvoiceDTO issued = issuedInvoice(customer, PaymentTerm.CASH);
            salesInvoiceService.registerPayment(issued.id(), issued.payments().get(0).id(), collection("10.00"));

            assertThatThrownBy(() -> salesInvoiceService.update(issued.id(), request(customer, "Motivo", "5.00")))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("pagos registrados");
        }

        @Test
        @DisplayName("no se edita una factura pagada")
        void paidNotEditable() {
            Customer customer = newCustomer();
            SalesInvoiceDTO issued = issuedInvoice(customer, PaymentTerm.CASH);
            salesInvoiceService.registerPayment(issued.id(), issued.payments().get(0).id(),
                    collection("121.00"));

            assertThatThrownBy(() -> salesInvoiceService.update(issued.id(), request(customer, "Motivo", "5.00")))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("Factura rectificativa")
    class Rectification {

        @Test
        @DisplayName("anula la original: importes en negativo, serie R- propia y original anulada")
        void totalRectification() {
            SalesInvoiceDTO original = issuedInvoice(newCustomer(), PaymentTerm.NET_30);

            SalesInvoiceDTO rectification = salesInvoiceService.rectify(original.id(), "Cliente equivocado");

            assertThat(rectification.number()).isEqualTo("R-" + YEAR + "-0001");
            assertThat(rectification.rectifiedInvoiceId()).isEqualTo(original.id());
            assertThat(rectification.rectifiedInvoiceNumber()).isEqualTo(original.number());
            assertThat(rectification.rectificationReason()).isEqualTo("Cliente equivocado");
            assertThat(rectification.subtotal()).isEqualByComparingTo(original.subtotal().negate());
            assertThat(rectification.ivaAmount()).isEqualByComparingTo(original.ivaAmount().negate());
            assertThat(rectification.total()).isEqualByComparingTo(original.total().negate());
            assertThat(rectification.lines().get(0).quantity()).isEqualTo(-1);
            assertThat(rectification.lines().get(0).subtotal()).isEqualByComparingTo("-100.00");
            // No hay nada que cobrar: nace pagada y sin vencimientos.
            assertThat(rectification.status()).isEqualTo(InvoiceStatus.PAID);
            assertThat(rectification.payments()).isEmpty();

            SalesInvoiceDTO reloaded = salesInvoiceService.findById(original.id());
            assertThat(reloaded.status()).isEqualTo(InvoiceStatus.CANCELLED);
            assertThat(reloaded.rectifiedByInvoiceNumber()).isEqualTo(rectification.number());
        }

        @Test
        @DisplayName("la serie R- es independiente de la serie F-")
        void separateSeries() {
            Customer customer = newCustomer();
            SalesInvoiceDTO first = issuedInvoice(customer, PaymentTerm.CASH);
            SalesInvoiceDTO second = issuedInvoice(customer, PaymentTerm.CASH);

            SalesInvoiceDTO rectificationOfSecond = salesInvoiceService.rectify(second.id(), "Error");
            SalesInvoiceDTO rectificationOfFirst = salesInvoiceService.rectify(first.id(), "Error");
            SalesInvoiceDTO next = issuedInvoice(customer, PaymentTerm.CASH);

            assertThat(rectificationOfSecond.number()).isEqualTo("R-" + YEAR + "-0001");
            assertThat(rectificationOfFirst.number()).isEqualTo("R-" + YEAR + "-0002");
            assertThat(next.number()).isEqualTo("F-" + YEAR + "-0003");
        }

        @Test
        @DisplayName("el motivo es obligatorio")
        void reasonRequired() {
            SalesInvoiceDTO original = issuedInvoice(newCustomer(), PaymentTerm.CASH);

            assertThatThrownBy(() -> salesInvoiceService.rectify(original.id(), "  "))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("motivo");
        }

        @Test
        @DisplayName("no se rectifica un borrador")
        void draftNotRectifiable() {
            SalesInvoiceDTO draft = draft(newCustomer(), line(newItem("10.00"), 1, null, IvaType.EXEMPT));

            assertThatThrownBy(() -> salesInvoiceService.rectify(draft.id(), "Motivo"))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("no se rectifica dos veces la misma factura")
        void notTwice() {
            SalesInvoiceDTO original = issuedInvoice(newCustomer(), PaymentTerm.CASH);
            salesInvoiceService.rectify(original.id(), "Primera");

            assertThatThrownBy(() -> salesInvoiceService.rectify(original.id(), "Segunda"))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("una rectificativa no se rectifica ni se edita")
        void rectificationIsFinal() {
            Customer customer = newCustomer();
            SalesInvoiceDTO original = issuedInvoice(customer, PaymentTerm.CASH);
            SalesInvoiceDTO rectification = salesInvoiceService.rectify(original.id(), "Error");

            assertThatThrownBy(() -> salesInvoiceService.rectify(rectification.id(), "Otra"))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("rectificativa");

            CreateSalesInvoiceRequestDTO edit = new CreateSalesInvoiceRequestDTO(customer.getId(),
                    PaymentTerm.CASH, null, null, null,
                    List.of(line(newItem("1.00"), 1, null, IvaType.EXEMPT)), "Motivo", null);
            assertThatThrownBy(() -> salesInvoiceService.update(rectification.id(), edit))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("rectificativa");
        }

        @Test
        @DisplayName("la anulación queda anotada en el historial de la original")
        void cancellationIsLogged() {
            SalesInvoiceDTO original = issuedInvoice(newCustomer(), PaymentTerm.CASH);
            SalesInvoiceDTO rectification = salesInvoiceService.rectify(original.id(), "Cliente equivocado");

            List<SalesInvoiceChangeDTO> changes = salesInvoiceService.findChanges(original.id());

            assertThat(changes).hasSize(1);
            assertThat(changes.get(0).reason()).isEqualTo("Cliente equivocado");
            assertThat(changes.get(0).changes().get(0)).contains(rectification.number());
        }
    }

    @Nested
    @DisplayName("Cobros")
    class Collections {

        // Factura de 100 € + 21 % = 121 €.
        private SalesInvoiceDTO invoice() {
            return issuedInvoice(newCustomer(), PaymentTerm.NET_30);
        }

        @Test
        @DisplayName("cobrar todo el vencimiento deja la factura pagada")
        void fullCollection() {
            SalesInvoiceDTO invoice = invoice();

            SalesInvoiceDTO result = salesInvoiceService.registerPayment(
                    invoice.id(), invoice.payments().get(0).id(), collection("121.00"));

            assertThat(result.status()).isEqualTo(InvoiceStatus.PAID);
            InvoicePaymentDTO payment = result.payments().get(0);
            assertThat(payment.paid()).isTrue();
            assertThat(payment.paymentDate()).isEqualTo(LocalDate.now());
            assertThat(payment.method()).isEqualTo(PaymentOption.TRANSFER);
        }

        @Test
        @DisplayName("un cobro parcial divide el vencimiento y deja el resto pendiente con la misma fecha")
        void partialCollectionSplits() {
            SalesInvoiceDTO invoice = invoice();
            LocalDate dueDate = invoice.payments().get(0).dueDate();

            SalesInvoiceDTO result = salesInvoiceService.registerPayment(
                    invoice.id(), invoice.payments().get(0).id(), collection("40.00"));

            assertThat(result.status()).isEqualTo(InvoiceStatus.PENDING);
            assertThat(result.payments()).hasSize(2);

            InvoicePaymentDTO paid = result.payments().stream().filter(InvoicePaymentDTO::paid).findFirst().orElseThrow();
            InvoicePaymentDTO pending = result.payments().stream().filter(p -> !p.paid()).findFirst().orElseThrow();
            assertThat(paid.amount()).isEqualByComparingTo("40.00");
            assertThat(pending.amount()).isEqualByComparingTo("81.00");
            assertThat(paid.dueDate()).isEqualTo(dueDate);
            assertThat(pending.dueDate()).isEqualTo(dueDate);
        }

        @Test
        @DisplayName("cobrar el resto de un parcial completa la factura")
        void completingAfterPartial() {
            SalesInvoiceDTO invoice = invoice();
            SalesInvoiceDTO afterPartial = salesInvoiceService.registerPayment(
                    invoice.id(), invoice.payments().get(0).id(), collection("40.00"));
            InvoicePaymentDTO pending = afterPartial.payments().stream().filter(p -> !p.paid()).findFirst().orElseThrow();

            SalesInvoiceDTO result = salesInvoiceService.registerPayment(invoice.id(), pending.id(), collection("81.00"));

            assertThat(result.status()).isEqualTo(InvoiceStatus.PAID);
            assertThat(result.payments()).allMatch(InvoicePaymentDTO::paid);
        }

        @Test
        @DisplayName("rechaza importes no válidos, fechas futuras o sin forma de pago")
        void invalidCollections() {
            SalesInvoiceDTO invoice = invoice();
            Long invoiceId = invoice.id();
            Long paymentId = invoice.payments().get(0).id();

            assertThatThrownBy(() -> salesInvoiceService.registerPayment(invoiceId, paymentId, collection("121.01")))
                    .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("mayor");
            assertThatThrownBy(() -> salesInvoiceService.registerPayment(invoiceId, paymentId, collection("0")))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> salesInvoiceService.registerPayment(invoiceId, paymentId,
                    new RegisterPaymentRequestDTO(new BigDecimal("10"), LocalDate.now().plusDays(1),
                            PaymentOption.CASH)))
                    .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("futura");
            assertThatThrownBy(() -> salesInvoiceService.registerPayment(invoiceId, paymentId,
                    new RegisterPaymentRequestDTO(new BigDecimal("10"), null, null)))
                    .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("forma de pago");
        }

        @Test
        @DisplayName("no se cobra un vencimiento ya cobrado ni de un borrador")
        void notCollectableTwiceNorDraft() {
            SalesInvoiceDTO invoice = invoice();
            Long paymentId = invoice.payments().get(0).id();
            salesInvoiceService.registerPayment(invoice.id(), paymentId, collection("50.00"));

            // El vencimiento original ya está cobrado (por 50); cobrarlo otra vez no se permite.
            assertThatThrownBy(() -> salesInvoiceService.registerPayment(invoice.id(), paymentId, collection("10.00")))
                    .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("ya está cobrado");

            SalesInvoiceDTO draft = draft(newCustomer(), line(newItem("10.00"), 1, null, IvaType.EXEMPT));
            assertThatThrownBy(() -> salesInvoiceService.registerPayment(draft.id(), 1L, collection("1.00")))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("deshacer un cobro parcial vuelve a juntar el vencimiento y deja la factura pendiente")
        void undoMergesPending() {
            SalesInvoiceDTO invoice = invoice();
            SalesInvoiceDTO afterPartial = salesInvoiceService.registerPayment(
                    invoice.id(), invoice.payments().get(0).id(), collection("40.00"));
            InvoicePaymentDTO paid = afterPartial.payments().stream().filter(InvoicePaymentDTO::paid).findFirst().orElseThrow();

            SalesInvoiceDTO result = salesInvoiceService.undoPayment(invoice.id(), paid.id(), "Cobro en factura equivocada");

            assertThat(result.status()).isEqualTo(InvoiceStatus.PENDING);
            assertThat(result.payments()).hasSize(1);
            assertThat(result.payments().get(0).amount()).isEqualByComparingTo("121.00");
            assertThat(result.payments().get(0).paid()).isFalse();
            assertThat(result.payments().get(0).paymentDate()).isNull();
            assertThat(result.payments().get(0).method()).isNull();
        }

        @Test
        @DisplayName("deshacer el cobro de una factura pagada la devuelve a pendiente")
        void undoPaidInvoice() {
            SalesInvoiceDTO invoice = invoice();
            Long paymentId = invoice.payments().get(0).id();
            salesInvoiceService.registerPayment(invoice.id(), paymentId, collection("121.00"));

            SalesInvoiceDTO result = salesInvoiceService.undoPayment(invoice.id(), paymentId, "Error");

            assertThat(result.status()).isEqualTo(InvoiceStatus.PENDING);
        }

        @Test
        @DisplayName("deshacer exige motivo y un vencimiento cobrado")
        void undoValidations() {
            SalesInvoiceDTO invoice = invoice();
            Long paymentId = invoice.payments().get(0).id();

            assertThatThrownBy(() -> salesInvoiceService.undoPayment(invoice.id(), paymentId, "Motivo"))
                    .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("no está cobrado");

            salesInvoiceService.registerPayment(invoice.id(), paymentId, collection("121.00"));
            assertThatThrownBy(() -> salesInvoiceService.undoPayment(invoice.id(), paymentId, " "))
                    .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("motivo");
        }

        @Test
        @DisplayName("un pago que no es de esa factura da no encontrado")
        void paymentOfAnotherInvoice() {
            SalesInvoiceDTO invoice = invoice();
            SalesInvoiceDTO other = invoice();

            assertThatThrownBy(() -> salesInvoiceService.registerPayment(
                    invoice.id(), other.payments().get(0).id(), collection("10.00")))
                    .isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        @DisplayName("cobros y deshacer quedan en el historial, separados de los cambios")
        void paymentsAreLogged() {
            SalesInvoiceDTO invoice = invoice();
            Long paymentId = invoice.payments().get(0).id();
            salesInvoiceService.registerPayment(invoice.id(), paymentId, collection("121.00"));
            salesInvoiceService.undoPayment(invoice.id(), paymentId, "Error");

            List<InvoiceChangeKind> kinds = salesInvoiceService.findChanges(invoice.id()).stream()
                    .map(SalesInvoiceChangeDTO::kind).toList();

            assertThat(kinds).containsExactlyInAnyOrder(InvoiceChangeKind.PAYMENT, InvoiceChangeKind.PAYMENT_UNDO);
        }
    }
}
