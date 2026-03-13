package com.productIQ.backend.dto.request;

import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SendOTPRequest {
    private String phone;
}
