package com.productIQ.backend.controller;

import java.util.ArrayList;
import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.productIQ.backend.dto.request.SendOTPRequest;
import com.productIQ.backend.dto.request.VerifyOTPRequest;
import com.productIQ.backend.dto.response.APIResponse;
import com.productIQ.backend.entity.User;
import com.productIQ.backend.service.OTPService;
import com.productIQ.backend.service.UserService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@Slf4j
@CrossOrigin(origins = "*")
public class AuthController {
    
    private final OTPService otpService;
    private final UserService userService;
    
    @PostMapping("/send-otp")
    public ResponseEntity<APIResponse> sendOTP(@RequestBody SendOTPRequest request) {
        String phone = request.getPhone();
        
        if (phone == null || phone.isEmpty()) {
            return ResponseEntity.badRequest()
                    .body(APIResponse.builder()
                            .error("Phone number required")
                            .build());
        }
        
        try {
            // Generate 6 digit OTP
            String otp = otpService.generateOTP();
            
            // Save to DB
            otpService.saveOTP(phone, otp);
            
            // Send via AuthKey
            boolean sentSMS = otpService.sendSMS(phone, otp);
            
            List<String> methods = new ArrayList<>();
            if (sentSMS) {
                methods.add("SMS");
            }
            
            String devNote = !methods.isEmpty() 
                    ? "Sent via " + String.join(" & ", methods)
                    : "Check server logs for OTP";
            
            return ResponseEntity.ok(APIResponse.builder()
                    .message("OTP sent successfully")
                    .devNote(devNote)
                    .build());
                    
        } catch (Exception e) {
            log.error("Failed to send OTP", e);
            return ResponseEntity.internalServerError()
                    .body(APIResponse.builder()
                            .error("Failed to send OTP")
                            .build());
        }
    }
    
    @PostMapping("/verify-otp")
    public ResponseEntity<APIResponse> verifyOTP(@RequestBody VerifyOTPRequest request) {
        String phone = request.getPhone();
        String otp = request.getOtp();
        
        if (phone == null || phone.isEmpty() || otp == null || otp.isEmpty()) {
            return ResponseEntity.badRequest()
                    .body(APIResponse.builder()
                            .error("Phone and OTP required")
                            .build());
        }
        
        try {
            // Verify OTP
            boolean isValid = otpService.verifyOTP(phone, otp);
            
            if (!isValid) {
                return ResponseEntity.badRequest()
                        .body(APIResponse.builder()
                                .error("Invalid or expired OTP")
                                .build());
            }
            
            // OTP Valid - Proceed to Login/Signup logic
            // Prepare location data
            String lat = null;
            String lon = null;
            String city = null;
            String state = null;
            String country = null;
            
            if (request.getLocation() != null) {
                lat = request.getLocation().getLatitude() != null 
                      ? String.valueOf(request.getLocation().getLatitude()) : null;
                lon = request.getLocation().getLongitude() != null 
                      ? String.valueOf(request.getLocation().getLongitude()) : null;
            }
            
            if (request.getAddress() != null) {
                city = request.getAddress().getCity();
                state = request.getAddress().getState();
                country = request.getAddress().getCountry();
            }
            
            // Check if user exists
            User existingUser = userService.findByPhone(phone).orElse(null);
            
            if (existingUser != null) {
                // Update location for existing user
                if (lat != null || lon != null || city != null || state != null || country != null) {
                    userService.updateUserLocation(phone, lat, lon, city, state, country);
                }
                
                // Fetch updated user
                User updatedUser = userService.findByPhone(phone).get();
                
                return ResponseEntity.ok(APIResponse.builder()
                        .message("Login successful")
                        .user(updatedUser)
                        .isNew(false)
                        .build());
            }
            
            // Create new user
            String userName = request.getName() != null ? request.getName() : "User";
            User newUser = userService.createUser(userName, phone, lat, lon, city, state, country);
            
            return ResponseEntity.status(201)
                    .body(APIResponse.builder()
                            .message("User created")
                            .user(newUser)
                            .isNew(true)
                            .build());
                            
        } catch (Exception e) {
            log.error("Verification failed", e);
            return ResponseEntity.internalServerError()
                    .body(APIResponse.builder()
                            .error("Verification failed")
                            .build());
        }
    }
    
    @PostMapping("/login")
    public ResponseEntity<APIResponse> login(@RequestBody VerifyOTPRequest request) {
        String name = request.getName();
        String phone = request.getPhone();
        
        if (name == null || name.isEmpty() || phone == null || phone.isEmpty()) {
            return ResponseEntity.badRequest()
                    .body(APIResponse.builder()
                            .error("Name and phone required")
                            .build());
        }
        
        try {
            // Prepare location data
            String lat = null;
            String lon = null;
            String city = null;
            String state = null;
            String country = null;
            
            if (request.getLocation() != null) {
                lat = request.getLocation().getLatitude() != null 
                      ? String.valueOf(request.getLocation().getLatitude()) : null;
                lon = request.getLocation().getLongitude() != null 
                      ? String.valueOf(request.getLocation().getLongitude()) : null;
            }
            
            if (request.getAddress() != null) {
                city = request.getAddress().getCity();
                state = request.getAddress().getState();
                country = request.getAddress().getCountry();
            }
            
            // Check if user exists
            User existingUser = userService.findByPhone(phone).orElse(null);
            
            if (existingUser != null) {
                // Update location
                if (lat != null || lon != null || city != null || state != null || country != null) {
                    userService.updateUserLocation(phone, lat, lon, city, state, country);
                }
                
                User updatedUser = userService.findByPhone(phone).get();
                
                return ResponseEntity.ok(APIResponse.builder()
                        .message("Login successful")
                        .user(updatedUser)
                        .isNew(false)
                        .build());
            }
            
            // Create new user
            User newUser = userService.createUser(name, phone, lat, lon, city, state, country);
            
            return ResponseEntity.status(201)
                    .body(APIResponse.builder()
                            .message("User created")
                            .user(newUser)
                            .isNew(true)
                            .build());
                            
        } catch (Exception e) {
            log.error("DB error", e);
            return ResponseEntity.internalServerError()
                    .body(APIResponse.builder()
                            .error("DB error")
                            .build());
        }
    }
}
