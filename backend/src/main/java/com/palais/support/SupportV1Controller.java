package com.palais.support;

import com.palais.entity.ContactMessage;
import com.palais.entity.NewsletterSubscription;
import com.palais.identity.JwtAuthFilter;
import com.palais.platform.SupportTicket;
import com.palais.platform.SupportTicketRepository;
import com.palais.repository.ContactRepository;
import com.palais.repository.NewsletterRepository;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class SupportV1Controller {

    private final NewsletterRepository newsletterRepository;
    private final ContactRepository contactRepository;
    private final SupportTicketRepository ticketRepository;

    public SupportV1Controller(
            NewsletterRepository newsletterRepository,
            ContactRepository contactRepository,
            SupportTicketRepository ticketRepository) {
        this.newsletterRepository = newsletterRepository;
        this.contactRepository = contactRepository;
        this.ticketRepository = ticketRepository;
    }

    @PostMapping("/newsletter/subscribe")
    public ResponseEntity<Map<String, Object>> subscribe(@RequestBody Map<String, String> body) {
        String email = body.get("email");
        if (email == null || !email.trim().matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Please enter a valid email address.");
        }
        String clean = email.trim().toLowerCase();
        if (newsletterRepository.findByEmail(clean).isPresent()) {
            return ResponseEntity.ok(Map.of("subscribed", true, "alreadySubscribed", true, "message", "You are already subscribed to Cloud Rasoi updates."));
        }
        newsletterRepository.save(NewsletterSubscription.builder().email(clean).build());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Map.of("subscribed", true, "message", "Thanks for subscribing to Cloud Rasoi!"));
    }

    @PostMapping("/contact")
    public ResponseEntity<Map<String, Object>> contact(@RequestBody Map<String, String> body) {
        String name = body.getOrDefault("name", "").trim();
        String email = body.getOrDefault("email", "").trim();
        String message = body.getOrDefault("message", "").trim();
        if (name.length() < 2 || !email.contains("@") || message.length() < 5) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Please provide a name, valid email, and message.");
        }
        contactRepository.save(ContactMessage.builder().name(name).email(email).message(message).build());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Map.of("received", true, "message", "Message received! Our team will get back to you shortly."));
    }

    @PostMapping("/support/tickets")
    public ResponseEntity<SupportTicket> createTicket(
            @AuthenticationPrincipal JwtAuthFilter.AuthPrincipal principal,
            @RequestBody Map<String, String> body) {
        String msg = body.getOrDefault("message", "").trim();
        if (msg.length() < 5) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Please describe your issue.");
        }
        SupportTicket ticket = ticketRepository.save(SupportTicket.builder()
                .publicId("tkt_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10))
                .userId(principal.userId())
                .orderPublicId(body.get("orderId"))
                .category(body.getOrDefault("category", "GENERAL"))
                .message(msg)
                .status("OPEN")
                .build());
        return ResponseEntity.status(HttpStatus.CREATED).body(ticket);
    }
}
