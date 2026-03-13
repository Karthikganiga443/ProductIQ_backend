package com.productIQ.backend.service;

import java.util.List;

import org.springframework.stereotype.Component;

import com.productIQ.backend.service.analyzer.BeverageAnalyzer;
import com.productIQ.backend.service.analyzer.BiscuitAnalyzer;
import com.productIQ.backend.service.analyzer.ChocolateAnalyzer;
import com.productIQ.backend.service.analyzer.DairyAnalyzer;
import com.productIQ.backend.service.analyzer.DefaultAnalyzer;
import com.productIQ.backend.service.analyzer.ProductAnalyzer;
import com.productIQ.backend.service.analyzer.SnackAnalyzer;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@Slf4j
public class ProductAnalyzerFactory {

    private final BeverageAnalyzer beverageAnalyzer;
    private final SnackAnalyzer snackAnalyzer;
    private final ChocolateAnalyzer chocolateAnalyzer;
    private final BiscuitAnalyzer biscuitAnalyzer;
    private final DairyAnalyzer dairyAnalyzer;
    private final DefaultAnalyzer defaultAnalyzer;

    public ProductAnalyzer getAnalyzer(String category) {

        if (category == null) {
            log.warn("Category null, using Default Analyzer");
            return defaultAnalyzer;
        }

        switch (category.toUpperCase()) {

            case "BEVERAGE":
                log.info("Using Beverage Analyzer");
                return beverageAnalyzer;

            case "SNACK":
                log.info("Using Snack Analyzer");
                return snackAnalyzer;

            case "BISCUIT":
                log.info("Using Biscuit Analyzer");
                return biscuitAnalyzer;

            case "CHOCOLATE":
                log.info("Using Chocolate Analyzer");
                return chocolateAnalyzer;

            case "DAIRY":
                log.info("Using Dairy Analyzer");
                return dairyAnalyzer;

            default:
                log.warn("Unknown category: {}, using Default Analyzer", category);
                return defaultAnalyzer;
        }
    }

    public String analyzeProduct(String category,
                                 String subCategory,
                                 List<String> imageUrls,
                                 String productContext,
                                 String locationContext) {

        ProductAnalyzer analyzer = getAnalyzer(category);

        log.info("Running analyzer for Category: {} | SubCategory: {}", category, subCategory);

        return analyzer.analyze(imageUrls, productContext, locationContext, subCategory);
    }
}