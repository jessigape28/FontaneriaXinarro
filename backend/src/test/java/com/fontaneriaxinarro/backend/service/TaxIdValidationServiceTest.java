package com.fontaneriaxinarro.backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.fontaneriaxinarro.backend.model.dto.CustomerDTO;
import com.fontaneriaxinarro.backend.model.dto.SupplierDTO;
import com.fontaneriaxinarro.backend.model.enums.CustomerType;
import com.fontaneriaxinarro.backend.model.enums.IvaType;
import com.fontaneriaxinarro.backend.model.enums.PaymentOption;
import com.fontaneriaxinarro.backend.support.IntegrationTest;

/** El DNI/NIE/CIF de clientes y proveedores se valida y se guarda normalizado, y no se puede repetir. */
class TaxIdValidationServiceTest extends IntegrationTest {

    @Autowired
    private CustomerService customerService;

    @Autowired
    private SupplierService supplierService;

    private CustomerDTO customer(String dniCif) {
        return new CustomerDTO(null, "Cliente", null, dniCif, null, null, CustomerType.INDIVIDUAL,
                IvaType.GENERAL_21, null, null, null, null, List.of(), null, null);
    }

    private SupplierDTO supplier(String cif) {
        return new SupplierDTO(null, "Proveedor", cif, null, null, null, PaymentOption.TRANSFER, null, null);
    }

    @Test
    @DisplayName("un cliente con DNI válido se guarda normalizado (mayúsculas, sin separadores)")
    void customerIsNormalized() {
        CustomerDTO saved = customerService.createCustomer(customer(" 12345678-z "));

        assertThat(saved.dniCif()).isEqualTo("12345678Z");
    }

    @Test
    @DisplayName("un cliente con DNI/NIE/CIF no válido se rechaza al crear y al editar")
    void customerInvalidRejected() {
        assertThatThrownBy(() -> customerService.createCustomer(customer("12345678A")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no es válido");

        CustomerDTO saved = customerService.createCustomer(customer("12345678Z"));
        assertThatThrownBy(() -> customerService.updateCustomer(saved.id(), customer("XXXX")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no es válido");
    }

    @Test
    @DisplayName("el mismo documento escrito de otra forma cuenta como repetido")
    void customerDuplicateAfterNormalizing() {
        customerService.createCustomer(customer("12345678Z"));

        assertThatThrownBy(() -> customerService.createCustomer(customer("12345678-z")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Ya existe un cliente");
    }

    @Test
    @DisplayName("un cliente puede ser empresa, con CIF válido")
    void customerWithCif() {
        assertThat(customerService.createCustomer(customer("b12345674")).dniCif()).isEqualTo("B12345674");
    }

    @Test
    @DisplayName("un proveedor con CIF válido se guarda normalizado y uno no válido se rechaza")
    void supplierValidation() {
        assertThat(supplierService.createSupplier(supplier("b-12345674")).cif()).isEqualTo("B12345674");

        assertThatThrownBy(() -> supplierService.createSupplier(supplier("B12345675")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no es válido");
    }

    @Test
    @DisplayName("un proveedor puede ser autónomo, con DNI o NIE válido")
    void supplierWithDniOrNie() {
        assertThat(supplierService.createSupplier(supplier("12345678Z")).cif()).isEqualTo("12345678Z");
        assertThat(supplierService.createSupplier(supplier("X1234567L")).cif()).isEqualTo("X1234567L");
    }

    @Test
    @DisplayName("el CIF de un proveedor no se puede repetir, escrito como se escriba, ni al editar")
    void supplierDuplicate() {
        supplierService.createSupplier(supplier("B12345674"));
        SupplierDTO other = supplierService.createSupplier(supplier("12345678Z"));

        assertThatThrownBy(() -> supplierService.createSupplier(supplier("b 12345674")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Ya existe un proveedor");

        assertThatThrownBy(() -> supplierService.updateSupplier(other.id(), supplier("B12345674")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Ya existe un proveedor");

        // Editar conservando su propio CIF sí se permite.
        assertThat(supplierService.updateSupplier(other.id(), supplier("12345678z")).cif()).isEqualTo("12345678Z");
    }
}
