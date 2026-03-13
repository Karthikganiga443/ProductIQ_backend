package com.productIQ.backend.dto.response;

import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class APIResponse {
    private String message;
    private Object user;
    private Boolean isNew;
    private String devNote;
    private String error;
}
