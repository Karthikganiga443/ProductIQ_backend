package com.productIQ.backend.dto.response;

import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProductAnalysisResponse {
    private String result;
    private String note;
    private String error;
}
