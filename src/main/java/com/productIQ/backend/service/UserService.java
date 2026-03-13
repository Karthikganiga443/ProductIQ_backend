package com.productIQ.backend.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.productIQ.backend.entity.User;
import com.productIQ.backend.repository.UserRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class UserService {
    
    private final UserRepository userRepository;
    
    @Transactional
    public User createUser(String name, String phone, String latitude, String longitude, 
                          String city, String state, String country) {
        User user = User.builder()
                .name(name)
                .phone(phone)
                .latitude(latitude)
                .longitude(longitude)
                .city(city)
                .state(state)
                .country(country)
                .build();
        
        return userRepository.save(user);
    }
    
    @Transactional(readOnly = true)
    public java.util.Optional<User> findByPhone(String phone) {
        return userRepository.findByPhone(phone);
    }
    
    @Transactional
    public User updateUserLocation(String phone, String latitude, String longitude,
                                   String city, String state, String country) {
        User user = userRepository.findByPhone(phone)
                .orElseThrow(() -> new RuntimeException("User not found"));
        
        if (latitude != null) {
            user.setLatitude(latitude);
        }
        if (longitude != null) {
            user.setLongitude(longitude);
        }
        if (city != null) {
            user.setCity(city);
        }
        if (state != null) {
            user.setState(state);
        }
        if (country != null) {
            user.setCountry(country);
        }
        
        return userRepository.save(user);
    }
}
