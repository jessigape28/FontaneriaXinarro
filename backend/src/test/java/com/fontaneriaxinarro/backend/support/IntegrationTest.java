package com.fontaneriaxinarro.backend.support;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import com.fontaneriaxinarro.backend.model.dto.CreateInvoiceLineRequestDTO;
import com.fontaneriaxinarro.backend.model.dto.CreateSalesInvoiceRequestDTO;
import com.fontaneriaxinarro.backend.model.dto.SalesInvoiceDTO;
import com.fontaneriaxinarro.backend.model.entity.Address;
import com.fontaneriaxinarro.backend.model.entity.Customer;
import com.fontaneriaxinarro.backend.model.entity.Item;
import com.fontaneriaxinarro.backend.model.entity.Supplier;
import com.fontaneriaxinarro.backend.model.entity.User;
import com.fontaneriaxinarro.backend.model.enums.CustomerType;
import com.fontaneriaxinarro.backend.model.enums.IvaType;
import com.fontaneriaxinarro.backend.model.enums.PaymentOption;
import com.fontaneriaxinarro.backend.model.enums.PaymentTerm;
import com.fontaneriaxinarro.backend.model.enums.Province;
import com.fontaneriaxinarro.backend.repository.ICustomerRepository;
import com.fontaneriaxinarro.backend.repository.IItemRepository;
import com.fontaneriaxinarro.backend.repository.ISupplierRepository;
import com.fontaneriaxinarro.backend.repository.IUserRepository;
import com.fontaneriaxinarro.backend.security.UserDetailsImpl;
import com.fontaneriaxinarro.backend.service.SalesInvoiceService;

/**
 * Base de los tests con base de datos: arranca la aplicación con el perfil "test" (H2 en memoria, nunca la
 * base real) y deshace todo al acabar cada test (@Transactional), así que los tests no se afectan entre sí.
 * Deja iniciada la sesión de un usuario, porque los servicios registran quién crea cada factura.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
public abstract class IntegrationTest {

    private static final AtomicInteger COUNTER = new AtomicInteger();

    @Autowired protected IUserRepository userRepository;
    @Autowired protected ICustomerRepository customerRepository;
    @Autowired protected ISupplierRepository supplierRepository;
    @Autowired protected IItemRepository itemRepository;
    @Autowired protected SalesInvoiceService salesInvoiceService;

    protected User user;

    @BeforeEach
    void logIn() {
        User newUser = new User();
        newUser.setUsername("tester" + COUNTER.incrementAndGet());
        newUser.setPassword("no-importa");
        newUser.setFullName("Usuario de Prueba");
        user = userRepository.save(newUser);

        UserDetailsImpl principal = new UserDetailsImpl(user);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    @AfterEach
    void logOut() {
        SecurityContextHolder.clearContext();
    }

    protected Customer newCustomer() {
        int n = COUNTER.incrementAndGet();

        Customer customer = new Customer();
        customer.setName("Cliente " + n);
        customer.setDniCif("B" + String.format("%07d", n));
        customer.setType(CustomerType.COMPANY);
        customer.setIvaType(IvaType.GENERAL_21);
        customer.setCreatedBy(user);

        return customerRepository.save(customer);
    }

    /** Añade una dirección al cliente (queda guardada con él). */
    protected Address addAddress(Customer customer, String street, String town, String postalCode) {
        Address address = new Address();
        address.setAlias("Obra");
        address.setStreet(street);
        address.setTown(town);
        address.setPostalCode(postalCode);
        address.setProvince(Province.MADRID);
        address.setCustomer(customer);
        customer.getAddresses().add(address);
        customerRepository.saveAndFlush(customer);

        // Al guardar al cliente se persiste una copia de la dirección (la de arriba sigue sin id): se devuelve la guardada.
        return customer.getAddresses().get(customer.getAddresses().size() - 1);
    }

    protected Supplier newSupplier() {
        int n = COUNTER.incrementAndGet();

        Supplier supplier = new Supplier();
        supplier.setName("Proveedor " + n);
        supplier.setCif("A" + String.format("%07d", n));
        supplier.setPaymentOption(PaymentOption.TRANSFER);
        supplier.setCreatedBy(user);

        return supplierRepository.save(supplier);
    }

    protected Item newItem(String price) {
        Item item = new Item();
        item.setName("Artículo " + COUNTER.incrementAndGet());
        item.setPrice(new BigDecimal(price));

        return itemRepository.save(item);
    }

    protected CreateInvoiceLineRequestDTO line(Item item, int quantity, String unitPrice, IvaType ivaType) {
        return new CreateInvoiceLineRequestDTO(item.getId(), null, quantity,
                unitPrice == null ? null : new BigDecimal(unitPrice), ivaType);
    }

    /** Borrador de venta con las líneas indicadas, plazo al contado. */
    protected SalesInvoiceDTO draft(Customer customer, CreateInvoiceLineRequestDTO... lines) {
        return draft(customer, PaymentTerm.CASH, lines);
    }

    protected SalesInvoiceDTO draft(Customer customer, PaymentTerm term, CreateInvoiceLineRequestDTO... lines) {
        return salesInvoiceService.createDraft(new CreateSalesInvoiceRequestDTO(
                customer.getId(), term, null, null, null, List.of(lines), null, null));
    }

    /** Factura de venta emitida (con número) de un solo artículo de 100 € al 21 %. */
    protected SalesInvoiceDTO issuedInvoice(Customer customer, PaymentTerm term) {
        Item item = newItem("100.00");
        SalesInvoiceDTO draft = draft(customer, term, line(item, 1, null, IvaType.GENERAL_21));

        return salesInvoiceService.issue(draft.id());
    }
}
