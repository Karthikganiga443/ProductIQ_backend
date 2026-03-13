package com.productIQ.backend.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.productIQ.backend.entity.ProductScan;

@Repository
public interface ProductScanRepository extends JpaRepository<ProductScan, Long> {
    long countByUserPhone(String userPhone);
}
