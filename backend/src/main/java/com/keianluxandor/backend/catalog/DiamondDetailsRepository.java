package com.keianluxandor.backend.catalog;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface DiamondDetailsRepository extends JpaRepository<DiamondDetails, UUID> {

    // The same report number can't be used twice by the same lab
    Optional<DiamondDetails> findByLabAndCertificateNumber(DiamondGrades.Lab lab, String certificateNumber);
}