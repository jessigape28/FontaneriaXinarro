package com.fontaneriaxinarro.backend.service;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.Optional;
import java.util.regex.Pattern;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fontaneriaxinarro.backend.model.dto.CompanyDTO;
import com.fontaneriaxinarro.backend.model.entity.Company;
import com.fontaneriaxinarro.backend.repository.ICompanyRepository;
import com.fontaneriaxinarro.backend.util.IbanValidator;
import com.fontaneriaxinarro.backend.util.TaxIdValidator;

/** Ficha de la empresa propietaria: una sola, que se crea la primera vez que se guarda. */
@Service
public class CompanyService {

    private static final int MAX_LOGO_BYTES = 1_048_576;
    private static final int MAX_LOGO_PIXELS = 4000;

    private static final Pattern POSTAL_CODE = Pattern.compile("\\d{5}");
    private static final Pattern EMAIL = Pattern.compile("[^@\\s]+@[^@\\s]+\\.[^@\\s]+");

    private final ICompanyRepository companyRepository;
    private final IssuerSnapshotService issuerSnapshotService;

    public CompanyService(ICompanyRepository companyRepository, IssuerSnapshotService issuerSnapshotService) {
        this.companyRepository = companyRepository;
        this.issuerSnapshotService = issuerSnapshotService;
    }

    /** Los datos guardados, o una ficha vacía si todavía no se ha rellenado. */
    @Transactional(readOnly = true)
    public CompanyDTO get() {
        return companyRepository.findFirstByOrderByIdAsc()
                .map(this::convertToDTO)
                .orElseGet(() -> new CompanyDTO(null, null, null, null, null, null, null, null, null, null, null, null));
    }

    /** Si todavía no hay datos mínimos (razón social y NIF) las facturas no se pueden imprimir con cabecera. */
    @Transactional(readOnly = true)
    public boolean isConfigured() {
        return companyRepository.findFirstByOrderByIdAsc()
                .filter(company -> notBlank(company.getLegalName()) && notBlank(company.getTaxId()))
                .isPresent();
    }

    @Transactional
    public CompanyDTO save(CompanyDTO request) {
        String legalName = clean(request.legalName());
        if (legalName == null) {
            throw new IllegalArgumentException("Indica la razón social o el nombre de la empresa");
        }

        if (!TaxIdValidator.isValid(request.taxId())) {
            throw new IllegalArgumentException(
                    "El NIF/CIF no es válido. Revisa el número y la letra o dígito de control");
        }

        String postalCode = clean(request.postalCode());
        if (postalCode != null && !POSTAL_CODE.matcher(postalCode).matches()) {
            throw new IllegalArgumentException("El código postal debe tener 5 cifras");
        }

        String email = clean(request.email());
        if (email != null && !EMAIL.matcher(email).matches()) {
            throw new IllegalArgumentException("El correo electrónico no es válido");
        }

        String iban = clean(request.iban());
        if (iban != null && !IbanValidator.isValid(iban)) {
            throw new IllegalArgumentException("El IBAN no es válido. Revisa que esté completo");
        }

        // Las facturas ya emitidas conservan los datos de antes del cambio.
        issuerSnapshotService.freezeIssuedInvoices();

        Company company = companyRepository.findFirstByOrderByIdAsc().orElseGet(Company::new);
        company.setLegalName(legalName);
        company.setTradeName(clean(request.tradeName()));
        company.setTaxId(TaxIdValidator.normalize(request.taxId()));
        company.setAddress(clean(request.address()));
        company.setPostalCode(postalCode);
        company.setTown(clean(request.town()));
        company.setProvince(request.province());
        company.setPhone(clean(request.phone()));
        company.setEmail(email);
        company.setWebsite(clean(request.website()));
        company.setIban(iban == null ? null : IbanValidator.normalize(iban));
        company.setInvoiceFooter(request.invoiceFooter() == null || request.invoiceFooter().isBlank()
                ? null
                : request.invoiceFooter().strip());

        return convertToDTO(companyRepository.save(company));
    }

    /** El logotipo guardado: la imagen y su tipo (image/png o image/jpeg). */
    public record Logo(byte[] data, String contentType) {}

    @Transactional(readOnly = true)
    public Optional<Logo> findLogo() {
        return companyRepository.findFirstByOrderByIdAsc()
                .filter(company -> company.getLogo() != null)
                .map(company -> new Logo(company.getLogo(), company.getLogoContentType()));
    }

    /**
     * Guarda o sustituye el logotipo. Se comprueba el contenido real del archivo (no lo que diga su extensión):
     * tiene que ser PNG o JPEG, legible, de hasta 1 MB y de dimensiones razonables.
     */
    @Transactional
    public void saveLogo(byte[] data) {
        Company company = companyRepository.findFirstByOrderByIdAsc()
                .orElseThrow(() -> new IllegalArgumentException(
                        "Guarda primero los datos de la empresa y después sube el logotipo"));

        if (data == null || data.length == 0) {
            throw new IllegalArgumentException("El archivo está vacío");
        }

        if (data.length > MAX_LOGO_BYTES) {
            throw new IllegalArgumentException("El logotipo pesa demasiado: el máximo es 1 MB");
        }

        String contentType = detectImageType(data);
        if (contentType == null) {
            throw new IllegalArgumentException("El logotipo tiene que ser una imagen PNG o JPEG");
        }

        checkImageSize(data);

        issuerSnapshotService.freezeIssuedInvoices();

        company.setLogo(data);
        company.setLogoContentType(contentType);
        companyRepository.save(company);
    }

    @Transactional
    public void deleteLogo() {
        issuerSnapshotService.freezeIssuedInvoices();

        companyRepository.findFirstByOrderByIdAsc().ifPresent(company -> {
            company.setLogo(null);
            company.setLogoContentType(null);
            companyRepository.save(company);
        });
    }

    // Por los primeros bytes del archivo: PNG empieza por 89 'PNG' y JPEG por FF D8 FF.
    private String detectImageType(byte[] data) {
        if (data.length >= 8 && (data[0] & 0xFF) == 0x89 && data[1] == 'P' && data[2] == 'N' && data[3] == 'G') {
            return "image/png";
        }

        if (data.length >= 3 && (data[0] & 0xFF) == 0xFF && (data[1] & 0xFF) == 0xD8 && (data[2] & 0xFF) == 0xFF) {
            return "image/jpeg";
        }

        return null;
    }

    // Lee solo las dimensiones (sin decodificar la imagen entera) para rechazar archivos corruptos o desmesurados.
    private void checkImageSize(byte[] data) {
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);

            if (!readers.hasNext()) {
                throw new IllegalArgumentException("No se ha podido leer la imagen del logotipo");
            }

            ImageReader reader = readers.next();

            try {
                reader.setInput(input);

                if (reader.getWidth(0) > MAX_LOGO_PIXELS || reader.getHeight(0) > MAX_LOGO_PIXELS) {
                    throw new IllegalArgumentException(
                            "La imagen es demasiado grande: el máximo es " + MAX_LOGO_PIXELS + " píxeles por lado");
                }
            } finally {
                reader.dispose();
            }
        } catch (IOException e) {
            throw new IllegalArgumentException("No se ha podido leer la imagen del logotipo");
        }
    }

    private CompanyDTO convertToDTO(Company company) {
        return new CompanyDTO(
                company.getLegalName(),
                company.getTradeName(),
                company.getTaxId(),
                company.getAddress(),
                company.getPostalCode(),
                company.getTown(),
                company.getProvince(),
                company.getPhone(),
                company.getEmail(),
                company.getWebsite(),
                company.getIban(),
                company.getInvoiceFooter(),
                company.getLogo() != null);
    }

    // Texto sin espacios sobrantes; vacío pasa a null.
    private String clean(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }
}
