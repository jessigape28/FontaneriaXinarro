package com.fontaneriaxinarro.backend.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.fontaneriaxinarro.backend.model.entity.SalesInvoiceChange;

public interface ISalesInvoiceChangeRepository extends JpaRepository<SalesInvoiceChange, Long> {

    List<SalesInvoiceChange> findBySalesInvoiceIdOrderByChangedAtDescIdDesc(Long salesInvoiceId);
}
