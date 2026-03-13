package com.productIQ.backend.repository;

import java.time.LocalDateTime;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.productIQ.backend.entity.OTP;

@Repository
public interface OTPRepository extends JpaRepository<OTP, Long> {
    
    @Query("SELECT o FROM OTP o WHERE o.phone = :phone AND o.otp = :otp AND o.expiresAt > :now ORDER BY o.createdAt DESC LIMIT 1")
    Optional<OTP> findValidOTP(@Param("phone") String phone, 
                               @Param("otp") String otp, 
                               @Param("now") LocalDateTime now);
    
    void deleteByPhone(String phone);
}
