package com.fontaneriaxinarro.backend.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.fontaneriaxinarro.backend.model.entity.IssuerSnapshot;

public interface IIssuerSnapshotRepository extends JpaRepository<IssuerSnapshot, Long> {

    // La copia más reciente: si los datos de la empresa no han cambiado, se reutiliza.
    Optional<IssuerSnapshot> findFirstByOrderByIdDesc();
}
