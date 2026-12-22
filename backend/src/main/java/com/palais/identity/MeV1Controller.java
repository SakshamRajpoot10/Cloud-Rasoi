package com.palais.identity;

import com.palais.entity.User;
import com.palais.entity.UserAddress;
import com.palais.repository.UserAddressRepository;
import com.palais.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/me")
public class MeV1Controller {

    private final UserRepository userRepository;
    private final UserAddressRepository addressRepository;

    public MeV1Controller(UserRepository userRepository, UserAddressRepository addressRepository) {
        this.userRepository = userRepository;
        this.addressRepository = addressRepository;
    }

    @GetMapping
    public Map<String, Object> getMe(@AuthenticationPrincipal JwtAuthFilter.AuthPrincipal principal) {
        User user = userRepository.findById(principal.userId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found."));
        return AuthV1Controller.toSafeUserDto(user);
    }

    @PatchMapping
    public Map<String, Object> updateMe(
            @AuthenticationPrincipal JwtAuthFilter.AuthPrincipal principal,
            @RequestBody Map<String, String> body) {
        User user = userRepository.findById(principal.userId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found."));
        if (body.containsKey("email")) user.setEmail(body.get("email"));
        if (body.containsKey("phone")) user.setPhone(body.get("phone"));
        if (body.containsKey("address")) user.setAddress(body.get("address"));
        return AuthV1Controller.toSafeUserDto(userRepository.save(user));
    }

    @GetMapping("/addresses")
    public List<UserAddress> listAddresses(@AuthenticationPrincipal JwtAuthFilter.AuthPrincipal principal) {
        return addressRepository.findByUserId(principal.userId());
    }

    @PostMapping("/addresses")
    public ResponseEntity<UserAddress> addAddress(
            @AuthenticationPrincipal JwtAuthFilter.AuthPrincipal principal,
            @RequestBody AddressRequest req) {
        if (req.addressLine() == null || req.addressLine().trim().length() < 5) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Please enter a valid delivery address.");
        }
        // No random coordinates! Unknown coordinates stay explicitly 0.0 until resolved.
        double lat = req.latitude() != null ? req.latitude() : 0.0;
        double lng = req.longitude() != null ? req.longitude() : 0.0;
        UserAddress addr = UserAddress.builder()
                .userId(principal.userId())
                .label(req.label() != null && !req.label().isBlank() ? req.label().trim() : "Home")
                .addressLine(req.addressLine().trim())
                .latitude(lat)
                .longitude(lng)
                .build();
        return ResponseEntity.status(HttpStatus.CREATED).body(addressRepository.save(addr));
    }

    @DeleteMapping("/addresses/{addressId}")
    public ResponseEntity<Map<String, String>> deleteAddress(
            @AuthenticationPrincipal JwtAuthFilter.AuthPrincipal principal,
            @PathVariable Long addressId) {
        UserAddress addr = addressRepository.findById(addressId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Address not found."));
        if (!addr.getUserId().equals(principal.userId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You cannot delete another customer's address.");
        }
        addressRepository.delete(addr);
        return ResponseEntity.ok(Map.of("message", "Address removed."));
    }

    public record AddressRequest(String label, String addressLine, Double latitude, Double longitude) {}
}
