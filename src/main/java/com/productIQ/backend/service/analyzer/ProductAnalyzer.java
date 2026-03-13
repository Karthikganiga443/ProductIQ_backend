package com.productIQ.backend.service.analyzer;

import java.util.List;

public interface ProductAnalyzer {
	 String analyze(List<String> imageUrls,
             String productContext,
             String locationContext,
             String subCategory);
}
