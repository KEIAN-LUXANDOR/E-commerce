package com.keianluxandor.backend.seller;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface SellerProfileRepository extends JpaRepository<SellerProfile, UUID> {

    // Locks the row, so two admins clicking at the same time can't both change it
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from SellerProfile p where p.userId = :id")
    Optional<SellerProfile> findByIdForUpdate(@Param("id") UUID id);

    // Admin list, newest first. search = '' means "no search", otherwise a lowercase LIKE pattern.
    @Query(value = """
            select p from SellerProfile p join User u on u.id = p.userId
            where (:search = '' or lower(u.email) like :search or lower(p.businessName) like :search)
            order by p.createdAt desc""",
           countQuery = """
            select count(p) from SellerProfile p join User u on u.id = p.userId
            where (:search = '' or lower(u.email) like :search or lower(p.businessName) like :search)""")
    Page<SellerProfile> search(@Param("search") String search, Pageable pageable);

    @Query(value = """
            select p from SellerProfile p join User u on u.id = p.userId
            where p.status = :status
              and (:search = '' or lower(u.email) like :search or lower(p.businessName) like :search)
            order by p.createdAt desc""",
           countQuery = """
            select count(p) from SellerProfile p join User u on u.id = p.userId
            where p.status = :status
              and (:search = '' or lower(u.email) like :search or lower(p.businessName) like :search)""")
    Page<SellerProfile> searchByStatus(@Param("status") SellerStatus status,
                                       @Param("search") String search,
                                       Pageable pageable);
}