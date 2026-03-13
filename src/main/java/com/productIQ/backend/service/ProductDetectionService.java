package com.productIQ.backend.service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.productIQ.backend.dto.request.ProductDetectionResult;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class ProductDetectionService {

    @Value("${cohere.api.key}")
    private String cohereApiKey;

    @Value("${cohere.api.url}")
    private String cohereApiUrl;

    @Value("${cohere.model}")
    private String model;

    private final ObjectMapper objectMapper;

    public ProductDetectionResult detectProductCategory(
            List<String> imageUrls,
            String productName,
            String brand,
            String category,
            String volumeSize,
            String packagingType,
            String extraInfo) throws Exception {

        if (cohereApiKey == null || cohereApiKey.isEmpty()) {
            throw new IllegalStateException("Cohere API key not configured");
        }

        if (imageUrls == null || imageUrls.isEmpty()) {
            throw new IllegalArgumentException("Image URL required for detection");
        }

        // Build product context from optional user inputs
        StringBuilder productContext = new StringBuilder();
        
        if (productName != null && !productName.isEmpty()) {
            productContext.append("Product Name: ").append(productName).append("\n");
        }
        if (brand != null && !brand.isEmpty()) {
            productContext.append("Brand: ").append(brand).append("\n");
        }
        if (category != null && !category.isEmpty()) {
            productContext.append("Category: ").append(category).append("\n");
        }
        if (volumeSize != null && !volumeSize.isEmpty()) {
            productContext.append("Volume/Size: ").append(volumeSize).append("\n");
        }
        if (packagingType != null && !packagingType.isEmpty()) {
            productContext.append("Packaging Type: ").append(packagingType).append("\n");
        }
        if (extraInfo != null && !extraInfo.isEmpty()) {
            productContext.append("Additional Info: ").append(extraInfo).append("\n");
        }

        String prompt = buildDetectionPrompt(productContext.toString());

        HttpClient client = HttpClient.newHttpClient();

        Map<String, Object> requestBody = Map.of(
                "model", model,
                "messages", List.of(
                        Map.of(
                                "role", "user",
                                "content", List.of(
                                        Map.of("type", "text", "text", prompt),
                                        Map.of(
                                                "type", "image_url",
                                                "image_url",
                                                Map.of("url", imageUrls.get(0))
                                        )
                                )
                        )
                )
        );

        String jsonBody = objectMapper.writeValueAsString(requestBody);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(cohereApiUrl))
                .timeout(Duration.ofSeconds(30))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + cohereApiKey)
                .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
                .build();

        HttpResponse<String> response =
                client.send(request, HttpResponse.BodyHandlers.ofString());

        if (response.statusCode() != 200) {
            log.error("Cohere API error: {}", response.body());
            throw new RuntimeException(
                    "Cohere API failed with status: " + response.statusCode()
            );
        }

        JsonNode jsonResponse = objectMapper.readTree(response.body());

        String text =
                jsonResponse
                        .path("message")
                        .path("content")
                        .get(0)
                        .path("text")
                        .asText();

        log.info("Product Detection Response: {}", text);

        return parseCategory(text);
    }

    private String buildDetectionPrompt(String productContext) {

        return """
You are an expert product classifier.

Analyze the product image and classify it into:

1. CATEGORY
2. SUB_CATEGORY

Choose the most appropriate option from the lists below.

-------------------------
PRODUCT CONTEXT (User Provided)
%s
-------------------------

Use the above product context along with the image to make a more accurate classification.

If the user provided product name, brand, or other details, use them to confirm your classification.

-------------------------
CATEGORIES AND SUBCATEGORIES
-------------------------

BEVERAGE

Subcategories:
- Bottled Water
- Carbonated Soft Drinks
- Fruit Juices / Fruit Drinks
- Energy Drinks
- Sports Drinks
- Ready-to-Drink Tea
- Ready-to-Drink Coffee
- Dairy Beverages
- Plant-Based Beverages
- Functional / Health Drinks

SNACK

Subcategories:
- Potato Chips
- Tortilla Chips
- Nachos
- Popcorn
- Extruded Snacks
- Namkeen / Savory Mixes
- Roasted Snacks
- Healthy Snacks
- Protein Snacks

BISCUIT

Subcategories:
- Cream Biscuits
- Digestive Biscuits
- Marie Biscuits
- Butter Biscuits
- Crackers
- Glucose Biscuits
- Oat Biscuits
- Sugar-Free Biscuits

CHOCOLATE

Subcategories:
- Milk Chocolate
- Dark Chocolate
- White Chocolate
- Wafer Chocolate
- Chocolate Bars
- Chocolate Bites
- Chocolate Spread
- Chocolate Coated Snacks

DAIRY

Subcategories:
- Milk
- Flavoured Milk
- Yogurt / Curd
- Greek Yogurt
- Buttermilk
- Cheese
- Paneer
- Butter
- Ghee
- Ice Cream

OTHER

Subcategories:
- Unknown Product
- Non-Food Product
- Cannot Identify

-------------------------
EXAMPLES
-------------------------

Coca Cola →
{
 "category": "BEVERAGE",
 "subCategory": "Carbonated Soft Drinks"
}

Bisleri →
{
 "category": "BEVERAGE",
 "subCategory": "Bottled Water"
}

Lays →
{
 "category": "SNACK",
 "subCategory": "Potato Chips"
}

Oreo →
{
 "category": "BISCUIT",
 "subCategory": "Cream Biscuits"
}

KitKat →
{
 "category": "CHOCOLATE",
 "subCategory": "Wafer Chocolate"
}

Amul Milk →
{
 "category": "DAIRY",
 "subCategory": "Milk"
}

-------------------------
OUTPUT FORMAT (STRICT JSON)
-------------------------

{
  "category": "CATEGORY_NAME",
  "subCategory": "SUB_CATEGORY_NAME"
}

-------------------------
RULES
-------------------------
1. Return ONLY JSON
2. Do NOT include markdown
3. Do NOT include explanations
4. Do NOT include extra text
5. Always select the closest matching subcategory
""".formatted(productContext != null && !productContext.isEmpty() ? productContext : "No additional context provided");
    }

    private ProductDetectionResult parseCategory(String jsonText) {

        try {

            if (jsonText == null || jsonText.isBlank()) {
                return new ProductDetectionResult("OTHER", "UNKNOWN");
            }

            String cleanJson = jsonText.trim();

            if (cleanJson.startsWith("```json")) {
                cleanJson = cleanJson.substring(7);
            }

            if (cleanJson.endsWith("```")) {
                cleanJson = cleanJson.substring(0, cleanJson.length() - 3);
            }

            cleanJson = cleanJson.trim();

            JsonNode json = objectMapper.readTree(cleanJson);

            String category = json.path("category").asText("OTHER");
            String subCategory = json.path("subCategory").asText("UNKNOWN");

            log.info("Detected Category: {}", category);
            log.info("Detected SubCategory: {}", subCategory);

            return new ProductDetectionResult(category, subCategory);

        } catch (Exception e) {

            log.error("Failed to parse detection response: {}", jsonText, e);

            return new ProductDetectionResult("OTHER", "UNKNOWN");
        }
    }
}