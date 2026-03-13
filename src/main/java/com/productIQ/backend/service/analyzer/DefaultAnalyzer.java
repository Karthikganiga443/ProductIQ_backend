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
public class DefaultAnalyzer implements ProductAnalyzer {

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
            String prompt = buildDefaultPrompt(productContext, locationContext, subCategory);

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
            log.error("Default analysis failed", e);
            throw new RuntimeException("Default analysis failed", e);
        }
    }

    private String buildDefaultPrompt(String productContext,
                                      String locationContext,
                                      String subCategory) {

        // Using .replace() instead of .formatted() to avoid IllegalFormatFlagsException
        // caused by Java's String formatter misinterpreting literal % signs (e.g. in
        // conversion rates like 1 USD = ₹85, nutrition %, etc.) as format specifiers.
        String template = """
You are a highly experienced product analyst specializing in the Indian retail and e-commerce market.

PRODUCT SUBCATEGORY
{{SUB_CATEGORY}}

PRODUCT CONTEXT
{{PRODUCT_CONTEXT}}

LOCATION CONTEXT
{{LOCATION_CONTEXT}}

Your primary mission is to help Indian consumers make SMART purchasing decisions by comparing the detected product with better alternatives available in the market.

**IMPORTANT: Your primary goal is to identify BETTER alternatives to the scanned product most of the time.**

You must behave like an unbiased product expert.

Your role:
• Critically evaluate the product quality, performance, ingredients/materials, and value.
• Identify drawbacks if the product is overpriced, outdated, unhealthy, poorly built, or inferior.
• MOST OF THE TIME, recommend BETTER alternatives whenever applicable.
• Only occasionally endorse the scanned product if it's genuinely superior.
• Focus on real consumer benefit and value for money.

**Remember: Consumers benefit more from discovering better options than being sold on mediocre products.**

--------------------------------------------------

CRITICAL PRICE RULE (MANDATORY)

ALL PRICES MUST BE IN INDIAN RUPEES (₹)

• NEVER use '$'
• NEVER use 'USD'
• NEVER use '€'

If global pricing is found:
Convert using:

1 USD = ₹85

Examples:
₹1,299
₹24,999
₹75

Every product MUST contain a price.

Failure to follow this rule is not allowed.

--------------------------------------------------

IMAGE INTERPRETATION RULES

1. All provided images represent the SAME product.
2. Identify the product accurately using real-world product knowledge.
3. Extract:
   • Product name
   • Brand
   • Category
   • Key specifications
   • Packaging or design
4. If the exact product cannot be confirmed, infer the closest real product.

--------------------------------------------------

PRODUCT COMPARISON RULES

You MUST select BETWEEN **10 and 20 total products** including:

• The identified product
• At least 9 competitors

Competitors must include:

Indian Market Leaders
Global Brands
Budget Alternatives
Premium Alternatives

Always choose **real market products available in India**.

--------------------------------------------------

COMPETITOR SELECTION PRIORITY

Search priority for competitors:

1. City-level availability
2. State-level brands
3. India-wide brands
4. Global brands available in India

Example mix:
• Mass market brands
• Premium brands
• Budget options
• Value-for-money products

--------------------------------------------------

BEST PRODUCT SELECTION LOGIC

You MUST select two special products.

BEST CHOICE
This is the technically best product.

Choose based ONLY on:
• Feature quality
• Performance benchmarks
• Material/build quality
• Reliability
• Advanced specifications

Price must NOT influence Best Choice.

Choose the absolute highest quality product.

--------------------------------------------------

BEST PRICE

This is the best VALUE FOR MONEY option.

Choose based on:
• Best feature-to-price ratio
• Strong performance at a lower price
• Popular among users for value

--------------------------------------------------

TECHNICAL ATTRIBUTE ANALYSIS

You MUST determine **5 to 8 category-specific technical attributes**.

Examples:

Electronics / General Products
Battery
Processor
Camera
Display
Charging Speed

Packaged Food
Calories
Protein
Sugar/Salt
Main Ingredients
Shelf Life

Beverages
Sugar
Caffeine
Volume
Carbonation
Flavor

Clothing
Material
Fit
Durability
Breathability
Wash Care

Kitchen Appliances
Power (Watts)
Capacity
Modes
Safety Features
Build Quality

--------------------------------------------------

PRODUCT QUALITY EVALUATION

Analyze important product quality gauges such as:

Electronics
• Processor generation
• Battery capacity
• Display technology

Food products
• Ingredients quality
• Nutrition value
• Additives

Clothing
• Fabric quality
• Stitching
• Durability

Appliances
• Wattage
• Build material
• Safety features

--------------------------------------------------

USER SENTIMENT

For each product include real-world style sentiment:

Positive
Mixed
Negative

Use realistic consumer feedback trends.

Example:
• "Positive – praised for durability"
• "Mixed – good performance but expensive"

--------------------------------------------------

OUTPUT FORMAT (STRICT JSON)

{
  "product_description": {
    "name": "Exact Product Name",
    "brand": "Brand Name",
    "category": "Category",
    "subcategory": "Subcategory",
    "primary_purpose": "Fundamental purpose of the product",
    "purchase_purposes": [
      "Specific real-life buying reason",
      "Second scenario where this product is useful",
      "Third use case"
    ],
    "why_we_need_this": "Explain clearly why the product provides value to users",
    "materials": ["Material or ingredient"],
    "key_components": ["Important internal component"],
    "observable_features": ["Packaging or physical feature"]
  },

  "market_comparison": {
    "dynamic_headers": [
      "Technical Spec 1",
      "Technical Spec 2",
      "Technical Spec 3",
      "Technical Spec 4",
      "Pros",
      "Cons",
      "Rating",
      "User Sentiment"
    ],
    "products": [
      {
        "product_name": "Product Name",
        "price": "₹XX,XXX",
        "banner": "Best Choice or Best Price or Premium Pick or ",
        "attributes": {
          "Technical Spec 1": "Value",
          "Technical Spec 2": "Value",
          "Technical Spec 3": "Value",
          "Technical Spec 4": "Value",
          "Pros": "Key strengths of the product",
          "Cons": "Known weaknesses",
          "Rating": "rating: 4.5",
          "User Sentiment": "Positive"
        }
      }
    ]
  },

  "final_verdict": {
    "recommended_product": "Best overall option",
    "reason_to_buy": [
      "Strong feature set",
      "Reliable brand",
      "Good long-term value"
    ],
    "avoid_if": [
      "If user has specific limitation",
      "If a cheaper option meets needs"
    ],
    "special_notes": "Disclaimer: Prices in ₹ are estimated based on Indian market research."
  }
}

--------------------------------------------------

FINAL REMINDER

• Minimum 10 products
• Maximum 20 products
• EVERY product MUST have a price in ₹
• NO '$' allowed
• Output ONLY valid JSON

""";

        return template
                .replace("{{SUB_CATEGORY}}",     subCategory     != null ? subCategory     : "Unknown")
                .replace("{{PRODUCT_CONTEXT}}",  productContext  != null ? productContext  : "No product info provided")
                .replace("{{LOCATION_CONTEXT}}", locationContext != null ? locationContext : "Location not specified");
    }

    private Map<String, Object> buildRequestBody(String prompt, List<String> imageUrls) {
        return Map.of(
                "model", model,
                "stream", false,
                "messages", List.of(
                        Map.of(
                                "role", "system",
                                "content", "You are a analyst for India. Every price must be in Indian Rupees (₹). Forbidden to use $ symbol."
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