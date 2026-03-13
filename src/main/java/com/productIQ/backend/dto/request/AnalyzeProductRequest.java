package com.productIQ.backend.dto.request;

import lombok.*;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AnalyzeProductRequest {
    private String imageDataUrl;
    private List<String> imageDataUrls;
    private String productName;
    private String brand;
    private String category;
    private String volumeSize;
    private String packagingType;
    private LocationData location;
    private AddressData address;
    private String extraInfo;
    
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
