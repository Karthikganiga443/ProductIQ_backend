package com.productIQ.backend.dto.request;

import lombok.*;
import java.util.Map;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SaveScanRequest {

    private String name;
    private String phone;
    private String productName;
    private String query;
    private String category;
    private String city;
    private String state;
    private String country;

  
    private Map<String, Object> analysisResult;
}