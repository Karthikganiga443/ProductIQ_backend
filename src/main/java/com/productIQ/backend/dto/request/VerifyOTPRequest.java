package com.productIQ.backend.dto.request;

import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VerifyOTPRequest {
    private String phone;
    private String otp;
    private String name;
    private LocationData location;
    private AddressData address;
    
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class LocationData {
        private Double latitude;
        private Double longitude;
    }
    
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class AddressData {
        private String city;
        private String state;
        private String country;
    }
}
