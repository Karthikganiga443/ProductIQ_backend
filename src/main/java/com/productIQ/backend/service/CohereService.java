package com.productIQ.backend.service;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.productIQ.backend.dto.request.ProductDetectionResult;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class CohereService {

    private final ProductDetectionService productDetectionService;
    private final ProductAnalyzerFactory analyzerFactory;

    @Value("${cohere.api.key}")
    private String cohereApiKey;

    /**
     * Two-step product analysis:
     * 1. Detect product category + subCategory
     * 2. Use category-specific analyzer
     */
    public String analyzeProduct(
            List<String> imageUrls,
            String productName,
            String brand,
            String category,
            String volumeSize,
            String packagingType,
            String city,
            String state,
            String country,
            Double latitude,
            Double longitude,
            String extraInfo) throws Exception {

        if (cohereApiKey == null || cohereApiKey.isEmpty()) {
            throw new IllegalStateException("COHERE_API_KEY not set");
        }

        log.info("=== STEP 1: Detecting Product Category ===");

        // STEP 1: Detect category + subCategory (pass user-provided product details)
        ProductDetectionResult detection = productDetectionService.detectProductCategory(
                imageUrls,
                productName,
                brand,
                category,
                volumeSize,
                packagingType,
                extraInfo
        );

        if (detection == null) {
            log.warn("Could not detect product category");
            return buildErrorResponse("Could not detect product category from image");
        }

        String detectedCategory = detection.getCategory();
        String detectedSubCategory = detection.getSubcategory();

        log.info("Detected Category: {}", detectedCategory);
        log.info("Detected SubCategory: {}", detectedSubCategory);

        // STEP 2: Build product context
        StringBuilder productContext = new StringBuilder();

        if (productName != null)
            productContext.append("Product Name: ").append(productName).append("\n");

        if (brand != null)
            productContext.append("Brand: ").append(brand).append("\n");

        if (category != null)
            productContext.append("Declared Category: ").append(category).append("\n");

        if (volumeSize != null)
            productContext.append("Volume/Size: ").append(volumeSize).append("\n");

        if (packagingType != null)
            productContext.append("Packaging Type: ").append(packagingType).append("\n");

        if (extraInfo != null && !extraInfo.isEmpty()) {
            productContext.append("Additional User Info: ").append(extraInfo).append("\n");
        }

        // STEP 3: Build location context
        StringBuilder locationContext = new StringBuilder();

        if (city != null && state != null && country != null) {
            locationContext.append(String.format(
                    "User location: %s, %s, %s. Consider local availability and pricing.\n",
                    city, state, country));
        } else if (latitude != null && longitude != null) {
            locationContext.append(String.format(
                    "User location: latitude %s, longitude %s. Consider local availability and pricing.\n",
                    latitude, longitude));
        }

        log.info("=== STEP 2: Analyzing with Specialized Analyzer ===");

        // STEP 4: Run analyzer
        String analysisResult = analyzerFactory.analyzeProduct(
                detectedCategory,
                detectedSubCategory,
                imageUrls,
                productContext.toString(),
                locationContext.toString()
        );

        log.info("Analysis completed successfully for category: {} / {}",
                detectedCategory, detectedSubCategory);

        return analysisResult;
    }

    private String buildErrorResponse(String errorMessage) {
        return """
{
  "error": "%s",
  "message": "Product analysis failed. Please try again with a clearer image."
}
""".formatted(errorMessage);
    }
}