package com.fontaneriaxinarro.backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.fontaneriaxinarro.backend.model.dto.CreateSalesInvoiceRequestDTO;
import com.fontaneriaxinarro.backend.model.dto.SalesInvoiceChangeDTO;
import com.fontaneriaxinarro.backend.model.dto.SalesInvoiceDTO;
import com.fontaneriaxinarro.backend.model.entity.Address;
import com.fontaneriaxinarro.backend.model.entity.Customer;
import com.fontaneriaxinarro.backend.model.enums.IvaType;
import com.fontaneriaxinarro.backend.model.enums.PaymentTerm;
import com.fontaneriaxinarro.backend.model.enums.Province;
import com.fontaneriaxinarro.backend.support.IntegrationTest;

/**
 * La factura guarda los datos del destinatario (nombre, NIF y dirección) para que editar luego al cliente no cambie
 * lo que ya se facturó.
 */
class RecipientSnapshotTest extends IntegrationTest {

    private CreateSalesInvoiceRequestDTO request(Customer customer, Long addressId, String reason) {
        return new CreateSalesInvoiceRequestDTO(customer.getId(), PaymentTerm.CASH, null, null, null,
                List.of(line(newItem("10.00"), 1, null, IvaType.EXEMPT)), reason, addressId);
    }

    private SalesInvoiceDTO draftWithAddress(Customer customer, Long addressId) {
        return salesInvoiceService.createDraft(request(customer, addressId, null));
    }

    @Test
    @DisplayName("por defecto toma el nombre, el NIF y la primera dirección del cliente")
    void defaultsToFirstAddress() {
        Customer customer = newCustomer();
        Address first = addAddress(customer, "C/ Mayor 1", "Madrid", "28001");
        addAddress(customer, "C/ Menor 2", "Getafe", "28901");

        SalesInvoiceDTO invoice = draftWithAddress(customer, null);

        assertThat(invoice.billingName()).isEqualTo(customer.getName());
        assertThat(invoice.billingTaxId()).isEqualTo(customer.getDniCif());
        assertThat(invoice.billingAddressId()).isEqualTo(first.getId());
        assertThat(invoice.billingStreet()).isEqualTo("C/ Mayor 1");
        assertThat(invoice.billingPostalCode()).isEqualTo("28001");
        assertThat(invoice.billingTown()).isEqualTo("Madrid");
        assertThat(invoice.billingProvince()).isEqualTo(Province.MADRID);
    }

    @Test
    @DisplayName("se puede elegir otra dirección del cliente, pero no una que no sea suya")
    void chosenAddress() {
        Customer customer = newCustomer();
        addAddress(customer, "C/ Mayor 1", "Madrid", "28001");
        Address second = addAddress(customer, "C/ Menor 2", "Getafe", "28901");
        Customer other = newCustomer();
        Address foreign = addAddress(other, "C/ Ajena 9", "Leganés", "28911");

        assertThat(draftWithAddress(customer, second.getId()).billingStreet()).isEqualTo("C/ Menor 2");

        assertThatThrownBy(() -> draftWithAddress(customer, foreign.getId()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no pertenece al cliente");
    }

    @Test
    @DisplayName("un cliente sin direcciones da una factura sin dirección, no un error")
    void customerWithoutAddress() {
        SalesInvoiceDTO invoice = draftWithAddress(newCustomer(), null);

        assertThat(invoice.billingName()).isNotNull();
        assertThat(invoice.billingStreet()).isNull();
        assertThat(invoice.billingAddressId()).isNull();
    }

    @Test
    @DisplayName("un borrador se pone al día con los datos del cliente al emitirlo")
    void draftRefreshesWhenIssued() {
        Customer customer = newCustomer();
        addAddress(customer, "C/ Mayor 1", "Madrid", "28001");
        SalesInvoiceDTO draft = draftWithAddress(customer, null);

        customer.setName("Nombre corregido");
        customer.getAddresses().get(0).setStreet("C/ Mayor 1 bis");
        customerRepository.saveAndFlush(customer);
        SalesInvoiceDTO issued = salesInvoiceService.issue(draft.id());

        assertThat(issued.billingName()).isEqualTo("Nombre corregido");
        assertThat(issued.billingStreet()).isEqualTo("C/ Mayor 1 bis");
    }

    @Test
    @DisplayName("una factura emitida conserva los datos aunque el cliente cambie después")
    void issuedInvoiceIsFrozen() {
        Customer customer = newCustomer();
        addAddress(customer, "C/ Mayor 1", "Madrid", "28001");
        String originalName = customer.getName();
        SalesInvoiceDTO issued = salesInvoiceService.issue(draftWithAddress(customer, null).id());

        customer.setName("Nombre nuevo");
        customer.setDniCif("12345678Z");
        customer.getAddresses().get(0).setStreet("C/ Otra 99");
        customerRepository.saveAndFlush(customer);

        SalesInvoiceDTO reloaded = salesInvoiceService.findById(issued.id());
        assertThat(reloaded.billingName()).isEqualTo(originalName);
        assertThat(reloaded.billingTaxId()).isEqualTo(issued.billingTaxId());
        assertThat(reloaded.billingStreet()).isEqualTo("C/ Mayor 1");
    }

    @Test
    @DisplayName("editar una emitida sin tocar cliente ni dirección no cambia el destinatario guardado")
    void editingOtherFieldsKeepsSnapshot() {
        Customer customer = newCustomer();
        Address address = addAddress(customer, "C/ Mayor 1", "Madrid", "28001");
        SalesInvoiceDTO issued = salesInvoiceService.issue(draftWithAddress(customer, null).id());

        customer.getAddresses().get(0).setStreet("C/ Cambiada 5");
        customerRepository.saveAndFlush(customer);
        SalesInvoiceDTO edited = salesInvoiceService.update(issued.id(), request(customer, address.getId(), "Corrección"));

        assertThat(edited.billingStreet()).isEqualTo("C/ Mayor 1");
    }

    @Test
    @DisplayName("cambiar la dirección de una emitida actualiza el destinatario y queda en el historial")
    void changingAddressOfIssuedIsLogged() {
        Customer customer = newCustomer();
        addAddress(customer, "C/ Mayor 1", "Madrid", "28001");
        Address second = addAddress(customer, "C/ Menor 2", "Getafe", "28901");
        SalesInvoiceDTO issued = salesInvoiceService.issue(draftWithAddress(customer, null).id());

        SalesInvoiceDTO edited = salesInvoiceService.update(issued.id(),
                request(customer, second.getId(), "La obra es en Getafe"));

        assertThat(edited.billingStreet()).isEqualTo("C/ Menor 2");
        assertThat(edited.billingTown()).isEqualTo("Getafe");

        List<SalesInvoiceChangeDTO> changes = salesInvoiceService.findChanges(issued.id());
        assertThat(changes).hasSize(1);
        assertThat(changes.get(0).changes()).anyMatch(line -> line.startsWith("Dirección de facturación"));
    }

    @Test
    @DisplayName("cambiar de cliente en una emitida toma los datos del nuevo cliente")
    void changingCustomerOfIssued() {
        Customer first = newCustomer();
        Customer second = newCustomer();
        addAddress(second, "C/ Nueva 7", "Alcorcón", "28920");
        SalesInvoiceDTO issued = salesInvoiceService.issue(draftWithAddress(first, null).id());

        SalesInvoiceDTO edited = salesInvoiceService.update(issued.id(), request(second, null, "Cliente equivocado"));

        assertThat(edited.billingName()).isEqualTo(second.getName());
        assertThat(edited.billingStreet()).isEqualTo("C/ Nueva 7");
    }

    @Test
    @DisplayName("la rectificativa lleva el mismo destinatario que la factura original, aunque el cliente haya cambiado")
    void rectificationCopiesRecipient() {
        Customer customer = newCustomer();
        addAddress(customer, "C/ Mayor 1", "Madrid", "28001");
        String originalName = customer.getName();
        SalesInvoiceDTO issued = salesInvoiceService.issue(draftWithAddress(customer, null).id());

        customer.setName("Nombre nuevo");
        customerRepository.saveAndFlush(customer);
        SalesInvoiceDTO rectification = salesInvoiceService.rectify(issued.id(), "Error");

        assertThat(rectification.billingName()).isEqualTo(originalName);
        assertThat(rectification.billingStreet()).isEqualTo("C/ Mayor 1");
        assertThat(rectification.billingTaxId()).isEqualTo(issued.billingTaxId());
    }
}
