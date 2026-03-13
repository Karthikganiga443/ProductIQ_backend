package com.productIQ.backend.dto.request;

import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProductDetectionResult {
    private String category;
    private String subcategory;
    
}
