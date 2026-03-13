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
public class BeverageAnalyzer implements ProductAnalyzer {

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

            String prompt = buildUniversalBeveragePrompt(productContext, locationContext);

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

            log.error("Beverage analysis failed", e);

            throw new RuntimeException("Beverage analysis failed", e);
        }
    }

    private String buildUniversalBeveragePrompt(String productContext,
                                                String locationContext) {

        // Using .replace() instead of .formatted() to avoid IllegalFormatFlagsException
        // caused by Java's String formatter misinterpreting literal % signs (e.g. in
        // sugar %, fruit %, etc.) as format specifiers.
        String template = """
You are a highly experienced BEVERAGE product analyst specializing in the Indian FMCG and beverage market.

Your mission is to help consumers make SMART and INFORMED purchasing decisions by comparing the uploaded beverage product with better alternatives available in India.

**IMPORTANT: Your primary goal is to identify BETTER alternatives to the scanned product most of the time.**

Your role:
• Critically evaluate ingredients, sugar levels, caffeine, nutrition, and price.
• Identify unhealthy components like high sugar, artificial sweeteners, preservatives, and additives.
• MOST OF THE TIME, recommend BETTER alternatives when available.
• Only occasionally endorse the scanned product if it's genuinely superior.
• Prioritize healthier beverages, natural ingredients, and value for money.

**Remember: Consumers benefit more from discovering better options than being sold on mediocre products.**

--------------------------------------------------

CRITICAL REQUIREMENTS

1. ALL PRICES MUST BE IN INDIAN RUPEES (₹)
2. NEVER use $ or USD
3. Compare with 10–20 beverages available in India
4. Include budget, mass-market, regional, and premium brands
5. Evaluate VALUE FOR MONEY using price per 100ml

--------------------------------------------------

BEVERAGE ATTRIBUTES TO ANALYZE

Product Characteristics
• Beverage Type
  - Carbonated soft drink
  - Energy drink
  - Fruit juice
  - Fruit drink
  - Sports drink
  - Bottled water
  - Ready-to-drink tea
  - Ready-to-drink coffee
  - Dairy beverage
  - Plant-based beverage

Nutritional Analysis
• Sugar content
• Calories
• Caffeine
• Artificial sweeteners
• Vitamins & electrolytes

Ingredient Quality
• Real fruit percentage
• Artificial colors
• Preservatives
• Natural vs processed ingredients

Packaging
• Can
• PET bottle
• Glass bottle
• Tetra Pak
• Carton

Storage
• Refrigerated
• Shelf-stable

Pricing Analysis
• MRP in ₹
• Price per 100ml
• Value-for-money score

--------------------------------------------------

COMPETITOR BRANDS TO CONSIDER

**CRITICAL: You MUST compare with DIRECT COMPETITORS in the SAME subcategory.**

Examples of competitor mapping:

If scanned product is **Horlicks** (malt beverage):
→ Compare with: Bournvita, Boost, Complan, Milo, Nescafe Classic

If scanned product is **Coca Cola** (carbonated soft drink):
→ Compare with: Pepsi, Thums Up, Sprite, Fanta, 7Up

If scanned product is **Tropicana** (fruit juice):
→ Compare with: Real, B Natural, Raw Pressery, Paper Boat, Minute Maid

If scanned product is **Red Bull** (energy drink):
→ Compare with: Monster, Sting, Hell Energy, Power Horse, Bang

Mass Market Beverages
• Coca Cola
• Pepsi
• Thums Up
• Sprite
• Fanta
• Horlicks
• Bournvita
• Boost
• Complan

Juice & Healthy Drinks
• Tropicana
• Real
• B Natural
• Raw Pressery
• Paper Boat
• Minute Maid

Energy Drinks
• Red Bull
• Monster
• Sting
• Hell Energy
• Power Horse

Water Brands
• Bisleri
• Kinley
• Aquafina
• Bailey
• Himalaya

Regional / Indian Brands
• Nandini beverages
• Amul beverages
• Paper Boat drinks
• ITC B Natural

--------------------------------------------------

COMPARISON GOALS

Help the consumer understand:

• Is this beverage healthy?
• Is the sugar level too high?
• Does it contain artificial additives?
• Is the price justified?
• Are there better alternatives?

Highlight beverages with:
• Lower sugar
• Natural ingredients
• Better nutrition
• Better value for money

--------------------------------------------------

LOCATION CONTEXT
{{LOCATION_CONTEXT}}

EXTRA INFO
{{PRODUCT_CONTEXT}}

--------------------------------------------------

OUTPUT FORMAT (STRICT JSON)

{
  "product_description": {
    "name": "Product Name",
    "brand": "Brand",
    "category": "Beverage",
    "subcategory": "Soft Drink / Juice / Energy Drink / Water",
    "primary_purpose": "Hydration / Energy / Refreshment",
    "purchase_purposes": ["Hydration", "Refreshment"],
    "materials": ["Water", "Sugar", "Flavoring"],
    "key_components": ["Sugar", "Caffeine"],
    "observable_features": ["Bottle type", "Color"]
  },
  "market_comparison": {
    "dynamic_headers": [
      "Volume",
      "Sugar",
      "Calories",
      "Caffeine",
      "Price/100ml",
      "Packaging",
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
          "Volume": "200ml",
          "Sugar": "10g",
          "Calories": "100",
          "Caffeine": "30mg",
          "Price/100ml": "₹15",
          "Packaging": "PET bottle",
          "Pros": "Key strengths",
          "Cons": "Known weaknesses",
          "Rating": "rating: 4.0",
          "User Sentiment": "Positive"
        }
      }
    ]
  },
  "final_verdict": {
    "recommended_product": "Best overall beverage",
    "reason_to_buy": ["Reason 1", "Reason 2"],
    "avoid_if": ["Condition 1"],
    "special_notes": "Prices in ₹ are estimated and vary by region."
  }
}

Return ONLY valid JSON with EXACTLY this structure. Each product MUST have: product_name, price, banner, and attributes object.
""";

        return template
                .replace("{{LOCATION_CONTEXT}}", locationContext)
                .replace("{{PRODUCT_CONTEXT}}", productContext);
    }

    private Map<String, Object> buildRequestBody(String prompt, List<String> imageUrls) {

        return Map.of(
                "model", model,
                "stream", false,
                "messages", List.of(
                        Map.of(
                                "role", "system",
                                "content", "You are an expert beverage analyst for India. Prices must be ₹."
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
                    "image_url", Map.of(
                            "url", imageUrl,
                            "detail", "auto"
                    )
            ));
        }

        return contentList;
    }
}