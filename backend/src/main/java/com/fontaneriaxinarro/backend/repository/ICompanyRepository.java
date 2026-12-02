package com.fontaneriaxinarro.backend.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.fontaneriaxinarro.backend.model.entity.Company;

public interface ICompanyRepository extends JpaRepository<Company, Long> {

    // Solo hay una ficha de empresa; si por lo que sea hubiera más, se toma la primera.
    Optional<Company> findFirstByOrderByIdAsc();
}
