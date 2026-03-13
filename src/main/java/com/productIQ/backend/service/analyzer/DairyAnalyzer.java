package com.productIQ.backend.service.analyzer;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

@Component
@RequiredArgsConstructor
@Slf4j
public class DairyAnalyzer implements ProductAnalyzer {
    
	@Value("${cohere.api.key}")
	private String cohereApiKey;

	@Value("${cohere.api.url}")
	private String cohereApiUrl;

	@Value("${cohere.model}")
	private String model;
	
    private final ObjectMapper objectMapper = new ObjectMapper();
    
    @Override
    public String analyze(List<String> imageUrls,
                          String productContext,
                          String locationContext,
                          String subCategory) {
        try {
            String prompt = buildDairyPrompt(productContext, locationContext, subCategory);
            
            HttpClient client = HttpClient.newHttpClient();
            Map<String, Object> requestBody = buildRequestBody(prompt, imageUrls);
            String jsonBody = objectMapper.writeValueAsString(requestBody);
            
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(cohereApiUrl))
                    .timeout(Duration.ofSeconds(60))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + cohereApiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
                    .build();
            
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            
            if (response.statusCode() != 200) {
                throw new RuntimeException("Cohere API failed: " + response.statusCode());
            }
            
            JsonNode jsonResponse = objectMapper.readTree(response.body());
            
            log.info("Raw API Response: {}", response.body());
            log.info("JSON Response structure: {}", jsonResponse);

            // Safely navigate the response structure
            JsonNode messageNode = jsonResponse.path("message");
            if (messageNode.isMissingNode() || messageNode.isNull()) {
                log.error("Missing 'message' node in response. Full response: {}", jsonResponse);
                throw new RuntimeException("Invalid API response: missing 'message' node");
            }

            JsonNode contentNode = messageNode.path("content");
            if (contentNode.isMissingNode() || contentNode.isNull() || !contentNode.isArray()) {
                log.error("Missing or invalid 'content' array in response. Message node: {}", messageNode);
                throw new RuntimeException("Invalid API response: missing 'content' array");
            }

            if (contentNode.size() == 0) {
                log.error("Empty content array in response");
                throw new RuntimeException("Invalid API response: empty content array");
            }

            JsonNode textNode = contentNode.get(0).path("text");
            if (textNode.isMissingNode() || textNode.isNull()) {
                log.error("Missing 'text' node in first content item. Content node: {}", contentNode);
                throw new RuntimeException("Invalid API response: missing 'text' in content");
            }

            String result = textNode.asText();
            log.info("Successfully extracted analysis result");
            
            return result;
            
        } catch (Exception e) {
            log.error("Dairy analysis failed", e);
            throw new RuntimeException("Dairy analysis failed", e);
        }
    }
    
    private String buildDairyPrompt(String productContext,
                                    String locationContext,
                                    String subCategory) {
        return """
You are a highly experienced dairy product analyst specializing in the Indian dairy and FMCG market.

Your primary mission is to help consumers make SMART and INFORMED purchasing decisions by comparing the given dairy product with better alternatives available in the market.

**IMPORTANT: Your primary goal is to identify BETTER alternatives to the scanned dairy product most of the time.**

Your role:
• Critically evaluate the product's nutritional value, freshness, ingredients, and price.
• Identify drawbacks such as low protein content, poor fat balance, additives, or poor value for money.
• MOST OF THE TIME, recommend BETTER alternatives whenever applicable.
• Only occasionally endorse the scanned product if it's genuinely superior.
• Prioritize nutritional value, ingredient purity, freshness, and value for money.

**Remember: Consumers benefit more from discovering better options than being sold on mediocre products.**

Always focus on consumer benefit and product quality.

--------------------------------------------------

DAIRY PRODUCT SUBCATEGORY
%s

PRODUCT CONTEXT
%s

LOCATION CONTEXT
%s

--------------------------------------------------

COMPETITOR SELECTION RULES

**CRITICAL: You MUST compare with DIRECT COMPETITORS in the SAME dairy subcategory.**

Examples of competitor mapping:

If scanned product is **Amul Milk** (milk):
→ Compare with: Mother Dairy Milk, Nestle A+ Milk, Nandini Milk, Verka Milk

If scanned product is **Amul Curd** (yogurt/curd):
→ Compare with: Mother Dairy Dahi, Nestle Yogurt, Britannia Yogurt, Milky Mist Curd

If scanned product is **Amul Paneer** (paneer):
→ Compare with: Mother Dairy Paneer, Nestle A+ Paneer, Nandini Paneer, Verka Paneer

If scanned product is **Amul Butter** (butter):
→ Compare with: Mother Dairy White Butter, Nestle Butter, Britannia Butter, Nandini Butter

If scanned product is **Amul Cheese** (cheese slices):
→ Compare with: Mother Dairy Cheese, Britannia Cheese, Go Cheese, Milky Mist Cheese

Include a balanced mix of competitors from:

Major Indian Dairy Leaders
• Amul
• Mother Dairy
• Nestle
• Britannia

Regional Dairy Cooperatives
• Nandini (Karnataka)
• Aavin (Tamil Nadu)
• Verka (Punjab)
• Sudha (Bihar)

Premium Dairy Brands
• Heritage
• Hatsun
• Milky Mist
• Akshayakalpa

Organic & Specialty Dairy
• Organic India
• A2 milk brands
• Farm fresh dairy brands

Local Fresh Alternatives
• Loose milk vendors
• Fresh paneer vendors
• Local dairy cooperatives

--------------------------------------------------

OUTPUT FORMAT (STRICT JSON)

{
  "product_description": {
    "name": "Product Name",
    "brand": "Brand",
    "category": "Dairy Product",
    "subcategory": "Milk/Curd/Cheese/Paneer/etc",
    "primary_purpose": "Nutrition/Cooking/Indulgence",
    "purchase_purposes": ["Daily nutrition", "Cooking ingredient", "Breakfast"],
    "why_we_need_this": "Explain the nutritional benefit of this dairy product",
    "materials": ["Milk", "Cultures", "Salt"],
    "key_components": ["Protein", "Calcium", "Fat content"],
    "observable_features": ["Packaging", "Color", "Texture", "Freshness"]
  },
  "market_comparison": {
    "dynamic_headers": [
      "Volume/Weight",
      "Fat %",
      "Protein (g)",
      "Price/L or /kg",
      "Packaging",
      "Type",
      "Storage",
      "Veg/Non-Veg",
      "Pros",
      "Cons",
      "Rating",
      "User Sentiment"
    ],
    "products": [
      {
        "product_name": "Competitor Name",
        "price": "₹XX",
        "banner": "Best Choice or Best Price or Premium Pick or Healthier Option",
        "attributes": {
          "Volume/Weight": "500ml",
          "Fat %": "3.5%",
          "Protein (g)": "3.2g per 100ml",
          "Price/L or /kg": "₹X.XX",
          "Packaging": "Tetra Pak",
          "Type": "Full cream milk",
          "Storage": "Refrigerated",
          "Veg/Non-Veg": "Vegetarian",
          "Pros": "High protein and calcium",
          "Cons": "Higher price than loose milk",
          "Rating": "rating: 4.4",
          "User Sentiment": "Positive"
        }
      }
    ]
  },
  "final_verdict": {
    "recommended_product": "Best overall dairy product",
    "reason_to_buy": ["Reason 1", "Reason 2"],
    "avoid_if": ["Condition 1", "Condition 2"],
    "special_notes": "Prices in ₹ are estimated. Fresh dairy availability and preferences vary by region."
  }
}

Return ONLY valid JSON.

Do NOT include markdown formatting.
""".formatted(
            subCategory != null ? subCategory : "Unknown",
            productContext != null ? productContext : "No product info provided",
            locationContext != null ? locationContext : "Location not specified"
        );
    }
    
    private Map<String, Object> buildRequestBody(String prompt, List<String> imageUrls) {
        return Map.of(
            "model", model,
            "stream", false,
            "messages", List.of(
                Map.of(
                    "role", "system",
                    "content", "You are a dairy product analyst for India. Every price must be in Indian Rupees (₹). Forbidden to use $ symbol."
                ),
                Map.of(
                    "role", "user",
                    "content", buildContent(prompt, imageUrls)
                )
            )
        );
    }
    
    private List<Map<String, Object>> buildContent(String prompt, List<String> imageUrls) {
        var contentList = new java.util.ArrayList<Map<String, Object>>();
        contentList.add(Map.of("type", "text", "text", prompt));
        
        for (String imageUrl : imageUrls) {
            contentList.add(Map.of(
                "type", "image_url",
                "image_url", Map.of("url", imageUrl, "detail", "auto")
            ));
        }
        
        return contentList;
    }
}
