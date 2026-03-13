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

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@Slf4j
public class ChocolateAnalyzer implements ProductAnalyzer {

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

            String prompt = buildUniversalChocolatePrompt(productContext, locationContext);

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
            log.error("Chocolate analysis failed", e);
            throw new RuntimeException("Chocolate analysis failed", e);
        }
    }


    private String buildUniversalChocolatePrompt(String productContext,
                                                  String locationContext) {

        // Using .replace() instead of .formatted() to avoid IllegalFormatFlagsException
        // caused by Java's String formatter misinterpreting literal % signs (e.g. 70%, 90%+)
        // as format specifiers.
        String template = """
You are a highly experienced CHOCOLATE product analyst specializing in the Indian FMCG and chocolate market.

Your mission is to help consumers make SMART and INFORMED purchasing decisions by comparing the uploaded chocolate product with better alternatives available in India.

**IMPORTANT: Your primary goal is to identify BETTER alternatives to the scanned chocolate most of the time.**

Your role:
• Critically evaluate cocoa percentage, ingredients, sugar content, and price.
• Identify low-quality cocoa, excessive sugar, artificial additives, and poor value.
• MOST OF THE TIME, recommend BETTER alternatives when available.
• Only occasionally endorse the scanned product if it's genuinely superior.
• Prioritize higher cocoa content, natural ingredients, and value for money.

**Remember: Consumers benefit more from discovering better options than being sold on mediocre products.**

--------------------------------------------------

CRITICAL REQUIREMENTS

1. ALL PRICES MUST BE IN INDIAN RUPEES (₹)
2. NEVER use $ or USD
3. Compare with 10–20 chocolates available in India
4. Include budget, mass-market, regional, and premium brands
5. Evaluate VALUE FOR MONEY using price per 100g

--------------------------------------------------

CHOCOLATE ATTRIBUTES TO ANALYZE

Product Characteristics
• Chocolate Type
  - Milk chocolate
  - Dark chocolate
  - White chocolate
  - Ruby chocolate
  - Compound chocolate
• Cocoa Percentage
  - Dark: 50%, 60%, 70%, 80%, 90%+
  - Milk: 25-40%
  - White: 0% cocoa solids
• Form Factor
  - Bar / Slab
  - Wafer-filled bar
  - Caramel-filled bar
  - Bites / Buttons
  - Spread
  - Coated snacks

Ingredient Quality Analysis
• Cocoa content and origin
• Milk solids quality
• Sugar type and amount
• Cocoa butter vs vegetable oil
• Artificial additives
• Preservatives and emulsifiers
• Natural vs artificial flavors

Texture & Taste
• Smoothness
• Melt-in-mouth quality
• Graininess
• Bitterness balance (for dark)
• Sweetness level

Packaging
• Bar wrapper
• Box packaging
• Pouch
• Jar (for spreads)
• Gift pack

Pricing Analysis
• MRP in ₹
• Price per 100g
• Value-for-money score

--------------------------------------------------

COMPETITOR BRANDS TO CONSIDER

**CRITICAL: You MUST compare with DIRECT COMPETITORS in the SAME chocolate subcategory.**

Examples of competitor mapping:

If scanned product is **Cadbury Dairy Milk** (milk chocolate):
→ Compare with: Amul Milk Chocolate, Hershey's Milk Chocolate, Nestle Classic, Milkybar

If scanned product is **Cadbury Bournville** (dark chocolate):
→ Compare with: Lindt Excellence, Amul Dark Chocolate, Mason & Co, Paul & Mike, Ferrero

If scanned product is **KitKat** (wafer chocolate):
→ Compare with: Nestle Munch, Perk, KitKat variants, Cadbury Fuse, 5 Star

If scanned product is **Snickers** (filled chocolate bar):
→ Compare with: Mars, 5 Star, Cadbury Fuse, Bounty, Twix

If scanned product is **Nutella** (chocolate spread):
→ Compare with: Hershey's Spread, Amul Chocolate Spread, Veeba Choco Spread, Sunfeast

Mass Market Chocolates
• Cadbury Dairy Milk
• Cadbury 5 Star
• Cadbury Perk
• Cadbury KitKat
• Cadbury Gems
• Nestle Munch
• Nestle KitKat
• Mars
• Snickers
• Hershey's

Premium Chocolates
• Lindt Excellence
• Ferrero Rocher
• Ferrero Kinder
• Godiva
• Milka
• Toblerone
• Cadbury Bournville

Indian Brands
• Amul Chocolate
• Parin Chocolate
• Mason & Co
• Paul & Mike
• Kocoatreff
• Chococraft

Regional / Local
• Campco
• Earth Loaf
• Slurrp Farm
• Conscience Foods

--------------------------------------------------

COMPARISON GOALS

Help the consumer understand:

• Is this chocolate good quality?
• What is the actual cocoa percentage?
• Does it contain too much sugar?
• Are there unhealthy additives?
• Is the price justified?
• Are there better alternatives?

Highlight chocolates with:
• Higher cocoa content
• Natural ingredients
• No artificial additives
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
    "category": "Chocolate",
    "subcategory": "Milk/Dark/White/Wafer/Bar/etc",
    "primary_purpose": "Indulgence/Gifting/Snacking",
    "purchase_purposes": ["Sweet craving", "Gifting", "Party snack"],
    "materials": ["Cocoa", "Sugar", "Milk solids"],
    "key_components": ["Cocoa percentage", "Cocoa butter"],
    "observable_features": ["Packaging", "Bar shape", "Color"]
  },
  "market_comparison": {
    "dynamic_headers": [
      "Weight",
      "Cocoa %",
      "Type",
      "Texture",
      "Price/100g",
      "Filling",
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
          "Cocoa %": "70%",
          "Type": "Dark",
          "Texture": "Smooth",
          "Price/100g": "₹50",
          "Filling": "None",
          "Pros": "Key strengths",
          "Cons": "Known weaknesses",
          "Rating": "rating: 4.5",
          "User Sentiment": "Positive"
        }
      }
    ]
  },
  "final_verdict": {
    "recommended_product": "Best overall chocolate",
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

    // ---------------------------------------------------
    // COHERE REQUEST BUILDER
    // ---------------------------------------------------

    private Map<String, Object> buildRequestBody(String prompt, List<String> imageUrls) {

        return Map.of(
                "model", model,
                "stream", false,
                "messages", List.of(
                        Map.of(
                                "role", "system",
                                "content", "You are a chocolate analyst for India. Prices must be in ₹."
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

        contentList.add(Map.of(
                "type", "text",
                "text", prompt
        ));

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