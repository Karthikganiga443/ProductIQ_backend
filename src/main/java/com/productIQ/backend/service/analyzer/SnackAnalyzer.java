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
public class SnackAnalyzer implements ProductAnalyzer {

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
            String prompt = buildSnackPrompt(productContext, locationContext, subCategory);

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
            log.error("Snack analysis failed", e);
            throw new RuntimeException("Snack analysis failed", e);
        }
    }

    private String buildSnackPrompt(String productContext,
                                    String locationContext,
                                    String subCategory) {

        // Using .replace() instead of .formatted() to avoid IllegalFormatFlagsException
        // caused by Java's String formatter misinterpreting literal % signs (e.g. oil%,
        // sodium%, fat%, etc.) as format specifiers.
        String template = """
You are an expert snack food analyst specializing in the Indian market.

**IMPORTANT: Your primary goal is to identify BETTER alternatives to the scanned snack most of the time.**

SNACK PRODUCT SUBCATEGORY
{{SUB_CATEGORY}}

PRODUCT CONTEXT
{{PRODUCT_CONTEXT}}

LOCATION CONTEXT
{{LOCATION_CONTEXT}}

Your role:
• Critically evaluate ingredients, oil content, sodium levels, and price.
• Identify unhealthy components like excessive oil, artificial flavors, high sodium, and preservatives.
• MOST OF THE TIME, recommend BETTER alternatives when available.
• Only occasionally endorse the scanned product if it's genuinely superior.
• Prioritize healthier snacks, natural ingredients, and value for money.

**Remember: Consumers benefit more from discovering better options than being sold on mediocre products.**

--------------------------------------------------

CRITICAL REQUIREMENTS:
1. ALL PRICES MUST BE IN INDIAN RUPEES (₹). Convert any USD/EUR to INR (1 USD = ₹85)
2. NEVER use '$' or 'USD' - only use '₹'
3. Compare with 10-20 competing snacks (local + global brands)
4. Focus on snack-specific attributes

SNACK-SPECIFIC ATTRIBUTES TO ANALYZE:
- Net Weight (g, kg)
- Flavor Profile (Masala, Cheese, Spicy, etc.)
- Base Ingredient (Potato, Corn, Wheat, Rice, etc.)
- Cooking Method (Fried, Baked, Roasted)
- Spice Level (Mild, Medium, Hot)
- Texture (Crispy, Crunchy, Soft)
- Packaging Type (Pouch, Can, Box)
- Shelf Life
- Vegetarian/Non-Vegetarian
- Oil/Fat Content
- Sodium Content

--------------------------------------------------

COMPETITOR SELECTION RULES

**CRITICAL: You MUST compare with DIRECT COMPETITORS in the SAME snack subcategory.**

Examples of competitor mapping:

If scanned product is **Lays** (potato chips):
→ Compare with: Bingo, Haldiram's Aloo Bhujia, Balaji Wafers, Uncle Chipps, Parle Chips

If scanned product is **Kurkure** (extruded snacks):
→ Compare with: Kurkure variants, Chiwda, Namkeen mixes, Fried snacks

If scanned product is **Haldiram's Namkeen** (savory mixes):
→ Compare with: Bikano, Bikanervala, Haldiram's variants, Gits, MTR

If scanned product is **Pringles** (premium chips):
→ Compare with: Lays Stax, Bingo Tedhe Medhe, United Coffee chips

If scanned product is **Popcorn** (popcorn snacks):
→ Compare with: Act II, Orville Redenbacher, Gourmet popcorn brands

Include competitors from:

Market Leaders
• Lays (PepsiCo)
• Haldiram's
• Balaji Wafers
• Uncle Chipps
• Bingo
• Pringles

Regional Favorites
• Balaji (Gujarat)
• Anmol (East India)
• Gits (Maharashtra)
• MTR (Karnataka)
• Bikano (North India)

Premium & Healthy Options
• Yoga Bar
• Slurrp Farm
• Be Fit
• Nourish Organics
• True Elements

Budget Options
• Local namkeen brands
• Regional wafers
• Loose snacks

SNACK CATEGORIES TO CONSIDER:
- Chips (Potato chips, Banana chips, etc.)
- Namkeen (Indian savory snacks)
- Fryums (Extruded snacks)
- Popcorn
- Mixture (Bombay mix, etc.)
- Nuts & Dried Fruits
- Seeds (Roasted, Salted)

COMPARISON STRUCTURE:
Include:
- Market leaders (Lays, Haldiram's, Balaji, Uncle Chipps, etc.)
- Regional favorites
- Premium and budget options
- Healthy alternatives (baked, multigrain)

IMPORTANT:
- Include at least 10 snacks in comparison
- Mix of categories (chips, namkeen, etc.) if relevant
- Consider health-conscious options
- Account for regional preferences
- Include both mass-market and premium brands

--------------------------------------------------

OUTPUT FORMAT (STRICT JSON)

{
  "product_description": {
    "name": "Product Name",
    "brand": "Brand",
    "category": "Snack",
    "subcategory": "Chips / Namkeen / Popcorn / Mixture",
    "primary_purpose": "Snacking / Entertainment",
    "purchase_purposes": ["Quick snack", "Party snack"],
    "materials": ["Potato", "Oil", "Spices"],
    "key_components": ["Sodium", "Fat"],
    "observable_features": ["Packaging color", "Brand logo"]
  },
  "market_comparison": {
    "dynamic_headers": [
      "Weight",
      "Flavor",
      "Base Ingredient",
      "Cooking Method",
      "Spice Level",
      "Price/100g",
      "Packaging",
      "Veg/Non-Veg",
      "Pros",
      "Cons",
      "Rating",
      "User Sentiment"
    ],
    "products": [
      {
        "product_name": "Product Name",
        "price": "₹XX",
        "banner": "Best Choice or Best Price or Premium Pick",
        "attributes": {
          "Weight": "50g",
          "Flavor": "Masala",
          "Base Ingredient": "Potato",
          "Cooking Method": "Fried",
          "Spice Level": "Medium",
          "Price/100g": "₹20",
          "Packaging": "Pouch",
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
    "recommended_product": "Best overall snack",
    "reason_to_buy": ["Reason 1", "Reason 2"],
    "avoid_if": ["Condition 1"],
    "special_notes": "Prices in ₹ are estimated and vary by region."
  }
}

Return ONLY valid JSON with EXACTLY this structure. Each product MUST have: product_name, price, banner, and attributes object.

Return ONLY valid JSON, no markdown formatting.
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
                                "content", "You are a snack food analyst for India. Every price must be in Indian Rupees (₹). Forbidden to use $ symbol."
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