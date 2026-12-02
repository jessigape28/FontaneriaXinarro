package com.fontaneriaxinarro.backend.service;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Objects;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fontaneriaxinarro.backend.model.entity.Company;
import com.fontaneriaxinarro.backend.model.entity.IssuerSnapshot;
import com.fontaneriaxinarro.backend.model.enums.InvoiceStatus;
import com.fontaneriaxinarro.backend.repository.ICompanyRepository;
import com.fontaneriaxinarro.backend.repository.IIssuerSnapshotRepository;
import com.fontaneriaxinarro.backend.repository.ISalesInvoiceRepository;

/** Fija en las facturas emitidas los datos de la empresa tal como estaban al emitirlas. */
@Service
public class IssuerSnapshotService {

    private final ICompanyRepository companyRepository;
    private final IIssuerSnapshotRepository snapshotRepository;
    private final ISalesInvoiceRepository salesInvoiceRepository;

    public IssuerSnapshotService(ICompanyRepository companyRepository,
            IIssuerSnapshotRepository snapshotRepository,
            ISalesInvoiceRepository salesInvoiceRepository) {
        this.companyRepository = companyRepository;
        this.snapshotRepository = snapshotRepository;
        this.salesInvoiceRepository = salesInvoiceRepository;
    }

    /**
     * La copia que corresponde a los datos actuales de la empresa: la última si no han cambiado, o una nueva.
     * Vacío si la empresa todavía no está configurada.
     */
    @Transactional
    public Optional<IssuerSnapshot> currentSnapshot() {
        return companyRepository.findFirstByOrderByIdAsc().map(company -> snapshotRepository.findFirstByOrderByIdDesc()
                .filter(latest -> matches(latest, company))
                .orElseGet(() -> snapshotRepository.save(copyOf(company))));
    }

    /**
     * Fija los datos actuales en las facturas emitidas que todavía no los tengan (las emitidas antes de existir esta
     * función, o antes de configurar la empresa). Hay que llamarlo antes de cambiar la ficha o el logotipo, para que
     * el cambio no las alcance.
     */
    @Transactional
    public void freezeIssuedInvoices() {
        var unfrozen = salesInvoiceRepository.findByStatusNotAndIssuerIsNull(InvoiceStatus.DRAFT);

        if (unfrozen.isEmpty()) {
            return;
        }

        currentSnapshot().ifPresent(snapshot -> unfrozen.forEach(invoice -> invoice.setIssuer(snapshot)));
    }

    private IssuerSnapshot copyOf(Company company) {
        IssuerSnapshot snapshot = new IssuerSnapshot();
        snapshot.setCreatedAt(LocalDateTime.now());
        snapshot.setLegalName(company.getLegalName());
        snapshot.setTradeName(company.getTradeName());
        snapshot.setTaxId(company.getTaxId());
        snapshot.setAddress(company.getAddress());
        snapshot.setPostalCode(company.getPostalCode());
        snapshot.setTown(company.getTown());
        snapshot.setProvince(company.getProvince());
        snapshot.setPhone(company.getPhone());
        snapshot.setEmail(company.getEmail());
        snapshot.setWebsite(company.getWebsite());
        snapshot.setIban(company.getIban());
        snapshot.setInvoiceFooter(company.getInvoiceFooter());
        // Se copian los bytes: la copia no debe compartir el array con la ficha, que puede cambiar.
        snapshot.setLogo(company.getLogo() == null ? null : company.getLogo().clone());
        snapshot.setLogoContentType(company.getLogoContentType());

        return snapshot;
    }

    private boolean matches(IssuerSnapshot snapshot, Company company) {
        return Objects.equals(snapshot.getLegalName(), company.getLegalName())
                && Objects.equals(snapshot.getTradeName(), company.getTradeName())
                && Objects.equals(snapshot.getTaxId(), company.getTaxId())
                && Objects.equals(snapshot.getAddress(), company.getAddress())
                && Objects.equals(snapshot.getPostalCode(), company.getPostalCode())
                && Objects.equals(snapshot.getTown(), company.getTown())
                && snapshot.getProvince() == company.getProvince()
                && Objects.equals(snapshot.getPhone(), company.getPhone())
                && Objects.equals(snapshot.getEmail(), company.getEmail())
                && Objects.equals(snapshot.getWebsite(), company.getWebsite())
                && Objects.equals(snapshot.getIban(), company.getIban())
                && Objects.equals(snapshot.getInvoiceFooter(), company.getInvoiceFooter())
                && Arrays.equals(snapshot.getLogo(), company.getLogo());
    }
}
