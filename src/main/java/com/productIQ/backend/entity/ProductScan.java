package com.productIQ.backend.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "product_scans")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProductScan {
    
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    private String userName;
    
    @Column(name = "user_phone", nullable = false)
    private String userPhone;
    
    private String productName;
    private String query;
    private String category;
    private String city;
    private String state;
    private String country;
    
    @Column(columnDefinition = "TEXT")
    private String analysisResult;
    
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;
    
    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }
}
