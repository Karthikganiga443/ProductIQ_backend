package com.productIQ.backend.controller;

import java.util.List;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.productIQ.backend.dto.request.AnalyzeProductRequest;
import com.productIQ.backend.dto.request.SaveScanRequest;
import com.productIQ.backend.dto.response.ProductAnalysisResponse;
import com.productIQ.backend.entity.ProductScan;
import com.productIQ.backend.repository.ProductScanRepository;
import com.productIQ.backend.service.CohereService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@Slf4j
@CrossOrigin(origins = "*")
public class ProductAnalysisController {

    private final CohereService cohereService;
    private final ProductScanRepository productScanRepository;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @PostMapping("/analyze-product")
    public ResponseEntity<ProductAnalysisResponse> analyzeProduct(@RequestBody AnalyzeProductRequest request) {
        try {

            // Extract image URLs
            List<String> urls = null;

            if (request.getImageDataUrls() != null && !request.getImageDataUrls().isEmpty()) {
                urls = request.getImageDataUrls();
            } else if (request.getImageDataUrl() != null) {
                urls = List.of(request.getImageDataUrl());
            }

            if (urls == null || urls.isEmpty()) {
                return ResponseEntity.badRequest()
                        .body(ProductAnalysisResponse.builder()
                                .error("At least one imageDataUrl is required")
                                .build());
            }

            // Extract location data
            String city = null;
            String state = null;
            String country = null;
            Double latitude = null;
            Double longitude = null;

            if (request.getAddress() != null) {
                city = request.getAddress().getCity();
                state = request.getAddress().getState();
                country = request.getAddress().getCountry();
            }

            if (request.getLocation() != null) {
                latitude = request.getLocation().getLatitude();
                longitude = request.getLocation().getLongitude();
            }

            // Call AI Service
            String result = cohereService.analyzeProduct(
                    urls,
                    request.getProductName(),
                    request.getBrand(),
                    request.getCategory(),
                    request.getVolumeSize(),
                    request.getPackagingType(),
                    city,
                    state,
                    country,
                    latitude,
                    longitude,
                    request.getExtraInfo()
            );

            return ResponseEntity.ok(
                    ProductAnalysisResponse.builder()
                            .result(result)
                            .note("AI-generated comparison. Prices are estimated in ₹.")
                            .build()
            );

        } catch (IllegalStateException e) {
            log.error("COHERE_API_KEY missing", e);

            return ResponseEntity.internalServerError()
                    .body(ProductAnalysisResponse.builder()
                            .error("COHERE_API_KEY missing")
                            .build());

        } catch (Exception e) {
            log.error("Analyze error", e);

            return ResponseEntity.internalServerError()
                    .body(ProductAnalysisResponse.builder()
                            .error("Analysis failed")
                            .build());
        }
    }

    @PostMapping("/save-scan")
    public ResponseEntity<Map<String, Object>> saveScan(@RequestBody SaveScanRequest request) {

        String phone = request.getPhone();

        if (phone == null || phone.isEmpty()) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "User phone is required"));
        }

        try {

            // Count scans for this user
            long scanCount = productScanRepository.countByUserPhone(phone);
            long newCount = scanCount + 1;

            String sequentialName =
                    newCount + ". " +
                    (request.getProductName() != null ? request.getProductName() : "Product");

            // Convert AI result (Map) → JSON String
            String analysisJson = objectMapper.writeValueAsString(request.getAnalysisResult());

            ProductScan productScan = ProductScan.builder()
                    .userName(request.getName())
                    .userPhone(phone)
                    .productName(sequentialName)
                    .query(request.getQuery())
                    .category(request.getCategory())
                    .city(request.getCity())
                    .state(request.getState())
                    .country(request.getCountry())
                    .analysisResult(analysisJson)
                    .build();

            productScanRepository.save(productScan);

            return ResponseEntity.ok(
                    Map.of(
                            "success", true,
                            "message", "Scan saved successfully",
                            "orderNumber", newCount
                    )
            );

        } catch (Exception e) {

            log.error("Save scan error", e);

            return ResponseEntity.internalServerError()
                    .body(Map.of("error", "Failed to save scan"));
        }
    }
}