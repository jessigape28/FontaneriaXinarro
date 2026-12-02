package com.fontaneriaxinarro.backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.fontaneriaxinarro.backend.model.dto.CompanyDTO;
import com.fontaneriaxinarro.backend.model.enums.Province;
import com.fontaneriaxinarro.backend.repository.ICompanyRepository;
import com.fontaneriaxinarro.backend.support.IntegrationTest;

/** La ficha de la empresa propietaria: una sola, con sus datos validados y normalizados. */
class CompanyServiceTest extends IntegrationTest {

    @Autowired
    private CompanyService companyService;

    @Autowired
    private ICompanyRepository companyRepository;

    private CompanyDTO company(String legalName, String taxId) {
        return new CompanyDTO(legalName, null, taxId, "C/ Mayor 1", "28001", "Madrid", Province.MADRID,
                "600 000 000", "info@xinarro.es", null, null, null);
    }

    @Test
    @DisplayName("sin datos guardados devuelve una ficha vacía y la empresa no está configurada")
    void emptyWhenNotConfigured() {
        CompanyDTO empty = companyService.get();

        assertThat(empty.legalName()).isNull();
        assertThat(empty.taxId()).isNull();
        assertThat(companyService.isConfigured()).isFalse();
    }

    @Test
    @DisplayName("guarda los datos, los normaliza y los devuelve")
    void saveAndGet() {
        CompanyDTO saved = companyService.save(new CompanyDTO("  Fontanería Xinarro S.L. ", "Xinarro", "b-12345674",
                " C/ Mayor 1 ", "28001", "Madrid", Province.MADRID, "600 000 000", "info@xinarro.es",
                "www.xinarro.es", "es91 2100 0418 4502 0005 1332", "  Inscrita en el Registro Mercantil  "));

        assertThat(saved.legalName()).isEqualTo("Fontanería Xinarro S.L.");
        assertThat(saved.taxId()).isEqualTo("B12345674");
        assertThat(saved.address()).isEqualTo("C/ Mayor 1");
        assertThat(saved.iban()).isEqualTo("ES9121000418450200051332");
        assertThat(saved.invoiceFooter()).isEqualTo("Inscrita en el Registro Mercantil");
        assertThat(saved.province()).isEqualTo(Province.MADRID);

        assertThat(companyService.get()).isEqualTo(saved);
        assertThat(companyService.isConfigured()).isTrue();
    }

    @Test
    @DisplayName("guardar otra vez actualiza la misma ficha: nunca hay más de una")
    void alwaysASingleRow() {
        companyService.save(company("Primera S.L.", "B12345674"));
        companyService.save(company("Segunda S.L.", "B12345674"));

        assertThat(companyRepository.count()).isEqualTo(1);
        assertThat(companyService.get().legalName()).isEqualTo("Segunda S.L.");
    }

    @Test
    @DisplayName("los campos opcionales en blanco se guardan como vacíos")
    void blankOptionalFields() {
        CompanyDTO saved = companyService.save(new CompanyDTO("Xinarro", "  ", "12345678Z", "", "", "  ", null, "",
                "", "", "", "   "));

        assertThat(saved.tradeName()).isNull();
        assertThat(saved.address()).isNull();
        assertThat(saved.postalCode()).isNull();
        assertThat(saved.email()).isNull();
        assertThat(saved.iban()).isNull();
        assertThat(saved.invoiceFooter()).isNull();
    }

    @Test
    @DisplayName("la razón social y un NIF válido son obligatorios")
    void requiredFields() {
        assertThatThrownBy(() -> companyService.save(company("  ", "B12345674")))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("razón social");
        assertThatThrownBy(() -> companyService.save(company("Xinarro", "B12345675")))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("NIF/CIF no es válido");
        assertThatThrownBy(() -> companyService.save(company("Xinarro", null)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("NIF/CIF no es válido");
    }

    @Test
    @DisplayName("valida código postal, correo e IBAN cuando se rellenan")
    void optionalFieldValidation() {
        assertThatThrownBy(() -> companyService.save(new CompanyDTO("Xinarro", null, "B12345674", null, "2800",
                null, null, null, null, null, null, null)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("código postal");

        assertThatThrownBy(() -> companyService.save(new CompanyDTO("Xinarro", null, "B12345674", null, null,
                null, null, null, "no-es-un-correo", null, null, null)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("correo");

        assertThatThrownBy(() -> companyService.save(new CompanyDTO("Xinarro", null, "B12345674", null, null,
                null, null, null, null, null, "ES9121000418450200051333", null)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("IBAN");
    }

    @Test
    @DisplayName("una ficha rechazada no deja nada guardado")
    void rejectedSaveStoresNothing() {
        assertThatThrownBy(() -> companyService.save(company("Xinarro", "B12345675")))
                .isInstanceOf(IllegalArgumentException.class);

        assertThat(companyRepository.count()).isZero();
    }
}
