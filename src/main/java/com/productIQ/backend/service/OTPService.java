package com.productIQ.backend.service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.Random;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.productIQ.backend.entity.OTP;
import com.productIQ.backend.repository.OTPRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class OTPService {
    
    private final OTPRepository otpRepository;
    
    @Value("${authkey.api.key}")
    private String authKeyApiKey;
    
    @Value("${authkey.sender.id}")
    private String authKeySenderId;
    
    @Value("${authkey.country.code}")
    private String authKeyCodeCountryCode;
    
    @Value("${authkey.dlt.template.id}")
    private String dltTemplateId;
    
    public String generateOTP() {
        Random random = new Random();
        int otp = 100000 + random.nextInt(900000);
        return String.valueOf(otp);
    }
    
    @Transactional
    public void saveOTP(String phone, String otp) {
        LocalDateTime expiresAt = LocalDateTime.now().plusMinutes(5);
        
        OTP otpEntity = OTP.builder()
                .phone(phone)
                .otp(otp)
                .expiresAt(expiresAt)
                .build();
        
        otpRepository.save(otpEntity);
        log.info("Generated OTP for {}: {}", phone, otp);
    }
    
    public boolean verifyOTP(String phone, String otp) {
        Optional<OTP> validOTP = otpRepository.findValidOTP(phone, otp, LocalDateTime.now());
        
        if (validOTP.isPresent()) {
            // Delete used OTP
            otpRepository.deleteById(validOTP.get().getId());
            return true;
        }
        
        return false;
    }
    
    public boolean sendSMS(String phone, String otp) {
        if (authKeyApiKey == null || authKeyApiKey.isEmpty() || "YOUR_AUTH_KEY".equals(authKeyApiKey)) {
            log.warn("AUTHKEY_API_KEY not set or is default. OTP will be logged to console only.");
            return false;
        }
        
        // Clean phone number (remove non-digits)
        String cleanPhone = phone.replaceAll("\\D+", "");
        if (cleanPhone.length() > 10) {
            cleanPhone = cleanPhone.substring(cleanPhone.length() - 10);
        }
        
        String companyName = "ProductIQ";
        String message = String.format("Use %s as your OTP to access your %s, OTP is confidential and valid for 5 mins This sms sent by authkey.io", 
                                       otp, companyName);
        
        try {
            HttpClient client = HttpClient.newHttpClient();
            
            StringBuilder urlBuilder = new StringBuilder("https://api.authkey.io/request?");
            urlBuilder.append("authkey=").append(authKeyApiKey);
            urlBuilder.append("&mobile=").append(cleanPhone);
            urlBuilder.append("&country_code=").append(authKeyCodeCountryCode);
            urlBuilder.append("&sender=").append(authKeySenderId);
            
            if (dltTemplateId != null && !dltTemplateId.isEmpty() && dltTemplateId.length() >= 5) {
                urlBuilder.append("&sid=").append(dltTemplateId);
                urlBuilder.append("&otp=").append(otp);
                urlBuilder.append("&company=").append(companyName);
                log.info("Sending SMS via SID {} with OTP {}", dltTemplateId, otp);
            } else {
                urlBuilder.append("&sms=").append(java.net.URLEncoder.encode(message, "UTF-8"));
                log.info("Sending SMS payload (fallback): {}", message);
            }
            
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(urlBuilder.toString()))
                    .GET()
                    .build();
            
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            String responseBody = response.body();
            
            log.info("AuthKey Response: {}", responseBody);
            
            // Parse response
            boolean sent = responseBody.toLowerCase().contains("submitted successfully") ||
                          (responseBody.contains("Message") && responseBody.contains("Submitted Successfully"));
            
            if (!sent) {
                log.warn("AuthKey SMS might have failed: {}", responseBody);
            }
            
            return sent;
            
        } catch (Exception e) {
            log.error("AuthKey Error:", e);
            return false;
        }
    }
}
