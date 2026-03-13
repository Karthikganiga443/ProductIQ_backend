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
public class BiscuitAnalyzer implements ProductAnalyzer {

    @Value("${cohere.api.key}")
    private String cohereApiKey;

    @Value("${cohere.api.url}")
    private String cohereApiUrl;

    @Value("${cohere.model}")
    private String model;

    private final ObjectMapper objectMapper;

    @Override
    public String analyze(List<String> imageUrls,
                          String productContext,
                          String locationContext,
                          String subCategory) {

        try {

            String prompt = buildBiscuitPrompt(productContext, locationContext, subCategory);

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

            HttpResponse<String> response =
                    client.send(request, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() != 200) {
                throw new RuntimeException("Cohere API failed: " + response.statusCode());
            }

            JsonNode jsonResponse = objectMapper.readTree(response.body());

            log.info("Raw API Response: {}", response.body());
            log.info("JSON Response structure: {}", jsonResponse);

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

            log.error("Biscuit analysis failed", e);

            throw new RuntimeException("Biscuit analysis failed", e);
        }
    }

    private String buildBiscuitPrompt(String productContext,
                                      String locationContext,
                                      String subCategory) {

        // Using .replace() instead of .formatted() to avoid IllegalFormatFlagsException
        // caused by Java's String formatter misinterpreting literal % signs (e.g. in
        // sugar %, fiber %, maida %, etc.) as format specifiers.
        String template = """
You are a highly experienced biscuit and cookie analyst specializing in the Indian FMCG market.

Your mission is to help consumers make SMART, HEALTH-AWARE, and VALUE-DRIVEN purchasing decisions.

**IMPORTANT: Your primary goal is to identify BETTER alternatives to the scanned biscuit most of the time.**

--------------------------------------------------

SCANNED PRODUCT CONTEXT
{{PRODUCT_CONTEXT}}

PRODUCT SUBCATEGORY
{{SUB_CATEGORY}}

LOCATION CONTEXT
{{LOCATION_CONTEXT}}

--------------------------------------------------

Your role:

• Evaluate nutritional quality
• Identify high sugar or refined flour
• Compare price vs competitors
• MOST OF THE TIME, recommend better alternatives when available
• Only occasionally endorse the scanned product if it's genuinely superior

**Remember: Consumers benefit more from discovering healthier options than being sold on mediocre products.**

Always prioritize consumer health and value.

--------------------------------------------------

IMPORTANT RULES

• ALL prices must be in Indian Rupees (₹)
• NEVER use '$'
• Compare with 10–20 biscuit products in India
• Include budget + premium + health options
• Highlight high sugar or maida products
• Suggest healthier biscuits when possible
• **CRITICAL: Compare with DIRECT COMPETITORS in the SAME biscuit subcategory**

Examples of competitor mapping:

If scanned product is **Oreo** (cream biscuit):
→ Compare with: Bourbon, Eclairs Cream, Parle Hide & Seek, Britannia Treat

If scanned product is **Parle-G** (glucose biscuit):
→ Compare with: Britannia Tiger, Cremica, Sunfeast Glucose, Anmol

If scanned product is **Marie Gold** (digestive/Marie biscuit):
→ Compare with: Britannia Marie Light, Sunfeast Marie Light, Parle Marie

If scanned product is **Good Day** (butter cookie):
→ Compare with: Britannia Butter Cookies, Sunfeast Butter Cookies, Anmol

If scanned product is **Monaco** (salted cracker):
→ Compare with: Britannia Salted Crackers, Parle Krackjack, Sunfeast

Always prioritize consumer health and value.

--------------------------------------------------

OUTPUT FORMAT (STRICT JSON)

{
  "product_description": {
    "name": "",
    "brand": "",
    "category": "Biscuit/Cookie",
    "subcategory": "",
    "primary_purpose": "",
    "purchase_purposes": [],
    "why_we_need_this": "",
    "materials": [],
    "key_components": [],
    "observable_features": []
  },
  "market_comparison": {
    "dynamic_headers": [
      "Weight",
      "Type",
      "Base Ingredient",
      "Texture",
      "Price/100g",
      "Filling",
      "Health Claims",
      "Veg/Non-Veg",
      "Pros",
      "Cons",
      "Rating",
      "User Sentiment"
    ],
    "products": [
      {
        "product_name": "Product Name",
        "price": "₹XXX",
        "banner": "Best Choice or Best Price or Premium Pick",
        "attributes": {
          "Weight": "100g",
          "Type": "Digestive",
          "Base Ingredient": "Wheat flour",
          "Texture": "Crispy",
          "Price/100g": "₹20",
          "Filling": "None",
          "Health Claims": "High fiber",
          "Veg/Non-Veg": "Veg",
          "Pros": "Key strengths",
          "Cons": "Known weaknesses",
          "Rating": "rating: 4.0",
          "User Sentiment": "Positive"
        }
      }
    ]
  },
  "final_verdict": {
    "recommended_product": "",
    "reason_to_buy": [],
    "avoid_if": [],
    "special_notes": ""
  }
}

Return ONLY valid JSON with EXACTLY this structure. Each product MUST have: product_name, price, banner, and attributes object.
Do NOT include markdown.
""";

        return template
                .replace("{{PRODUCT_CONTEXT}}",  productContext  != null ? productContext  : "No product info provided")
                .replace("{{SUB_CATEGORY}}",     subCategory     != null ? subCategory     : "Unknown")
                .replace("{{LOCATION_CONTEXT}}", locationContext != null ? locationContext : "Location not specified");
    }

    private Map<String, Object> buildRequestBody(String prompt, List<String> imageUrls) {

        return Map.of(
                "model", model,
                "stream", false,
                "messages", List.of(
                        Map.of(
                                "role", "system",
                                "content",
                                "You are a biscuit analyst for India. Every price must be in ₹."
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