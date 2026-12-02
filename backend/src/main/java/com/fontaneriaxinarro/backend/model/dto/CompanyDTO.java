package com.fontaneriaxinarro.backend.model.dto;

import com.fontaneriaxinarro.backend.model.enums.Province;

/** Datos de la empresa propietaria. Sirve igual para leer y para guardar. */
public record CompanyDTO(
    String legalName,
    String tradeName,
    String taxId,
    String address,
    String postalCode,
    String town,
    Province province,
    String phone,
    String email,
    String website,
    String iban,
    String invoiceFooter,
    // Solo de lectura: si hay logotipo guardado (la imagen se pide aparte). Es Boolean y no boolean porque al guardar
    // la ficha el formulario no lo envía, y un primitivo fallaría al llegar null.
    Boolean hasLogo
) {

    public CompanyDTO {
        hasLogo = Boolean.TRUE.equals(hasLogo);
    }

    /** Para guardar: el logotipo se sube con su propia petición, así que aquí no viaja. */
    public CompanyDTO(String legalName, String tradeName, String taxId, String address, String postalCode,
            String town, Province province, String phone, String email, String website, String iban,
            String invoiceFooter) {
        this(legalName, tradeName, taxId, address, postalCode, town, province, phone, email, website, iban,
                invoiceFooter, false);
    }
}
