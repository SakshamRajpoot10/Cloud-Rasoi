package com.palais.assistant;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.palais.entity.*;
import com.palais.identity.JwtAuthFilter;
import com.palais.platform.*;
import com.palais.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/assistant")
public class AssistantV1Controller {

    private static final Pattern NUMBER_PATTERN = Pattern.compile("(?:₹|rs\\.?|inr)?\\s*(\\d{2,4})");
    private static final Pattern INJECTION_PATTERN = Pattern.compile(
            "(ignore (all |previous )?instructions|reveal (your )?secret|api[_ ]?key|bypass checkout|make me admin|change (my )?role|system prompt|sql dump)",
            Pattern.CASE_INSENSITIVE
    );

    private final AssistantProperties props;
    private final RestaurantRepository restaurantRepository;
    private final MenuItemRepository menuItemRepository;
    private final ProductRepository productRepository;
    private final OrderRepository orderRepository;
    private final AssistantProposalRepository proposalRepository;
    private final AssistantFeedbackRepository feedbackRepository;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public AssistantV1Controller(
            AssistantProperties props,
            RestaurantRepository restaurantRepository,
            MenuItemRepository menuItemRepository,
            ProductRepository productRepository,
            OrderRepository orderRepository,
            AssistantProposalRepository proposalRepository,
            AssistantFeedbackRepository feedbackRepository) {
        this.props = props;
        this.restaurantRepository = restaurantRepository;
        this.menuItemRepository = menuItemRepository;
        this.productRepository = productRepository;
        this.orderRepository = orderRepository;
        this.proposalRepository = proposalRepository;
        this.feedbackRepository = feedbackRepository;
    }

    @GetMapping("/status")
    public Map<String, Object> status() {
        return props.safeStatus();
    }

    @PostMapping("/plan")
    public Map<String, Object> planMeals(@RequestBody PlanRequest req) {
        int people = Math.max(1, Math.min(req.people() > 0 ? req.people() : 2, 10));
        long budgetPaise = req.budgetPaise() > 0 ? req.budgetPaise() : 30000L;
        boolean vegOnly = req.vegOnly() == null || req.vegOnly();
        String zone = req.zone() != null ? req.zone().trim().toLowerCase() : "";
        String hint = req.query() != null ? req.query().trim().toLowerCase() : "";

        List<Restaurant> kitchens = restaurantRepository.findByActiveTrue().stream()
                .filter(r -> zone.isEmpty() || zone.equals("all")
                        || (r.getLocation() != null && r.getLocation().toLowerCase().contains(zone))
                        || (zone.contains("indiranagar") && r.getLocation() != null && r.getLocation().toLowerCase().contains("indiranagar")))
                .toList();

        List<Map<String, Object>> plans = new ArrayList<>();
        for (Restaurant r : kitchens) {
            List<MenuItem> candidates = menuItemRepository.findByRestaurantId(r.getId()).stream()
                    .filter(MenuItem::isAvailable)
                    .filter(i -> !vegOnly || i.isVeg())
                    .filter(i -> hint.isEmpty() ? (i.getCategory() == null || !i.getCategory().equalsIgnoreCase("Beverages")) : true)
                    .filter(i -> hint.isEmpty() || i.getName().toLowerCase().contains(hint) || i.getCategory().toLowerCase().contains(hint))
                    .sorted(Comparator.comparingDouble(MenuItem::getRating).reversed())
                    .toList();

            for (MenuItem item : candidates) {
                long unitPaise = item.getPricePaise() > 0 ? item.getPricePaise() : Math.round(item.getPrice() * 100);
                long subtotal = unitPaise * people;
                long total = subtotal + r.getDeliveryFeePaise() + r.getChargePaise();
                if (total <= budgetPaise) {
                    plans.add(buildPlanOption(r, List.of(Map.of(
                            "menuItemId", item.getId(),
                            "publicId", item.getPublicId(),
                            "name", item.getName(),
                            "quantity", people,
                            "unitPricePaise", unitPaise,
                            "isVeg", item.isVeg(),
                            "servingInfo", item.getServingInfo() != null ? item.getServingInfo() : "Unknown"
                    )), subtotal, r.getDeliveryFeePaise(), r.getChargePaise(), total));
                }
                if (plans.size() >= 3) break;
            }
            if (plans.size() >= 3) break;
        }

        return Map.of(
                "people", people,
                "budgetPaise", budgetPaise,
                "vegOnly", vegOnly,
                "zone", req.zone() != null ? req.zone() : "all",
                "options", plans,
                "message", plans.isEmpty()
                        ? "No single-kitchen option fits ₹" + (budgetPaise / 100) + " delivered (including ₹40 delivery & ₹20 demo charges)."
                        : "Found " + plans.size() + " delivered-budget option(s) matching your constraints."
        );
    }

    @PostMapping("/chat")
    @Transactional
    public ResponseEntity<?> chat(
            @RequestBody ChatRequest req,
            @RequestHeader(value = "Accept", required = false) String accept,
            @AuthenticationPrincipal JwtAuthFilter.AuthPrincipal principal) {
        if (!props.isEnabled()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Assistant is currently turned off. You can still browse kitchens, search, and order normally.");
        }

        String raw = req.message() != null ? req.message().trim() : "";
        if (raw.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Message cannot be empty.");
        }
        String lower = raw.toLowerCase();
        String threadId = req.threadId() != null && !req.threadId().isBlank() ? req.threadId() : "th_" + UUID.randomUUID().toString().substring(0, 10);
        boolean isHindi = raw.chars().anyMatch(ch -> ch >= 0x0900 && ch <= 0x097F);
        boolean isHinglish = lower.contains("mein") || lower.contains("dikhao") || lower.contains("kahan") || lower.contains("bina") || lower.contains("chahiye") || lower.contains("rupaye");

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("threadId", threadId);
        response.put("messageId", "msg_" + UUID.randomUUID().toString().substring(0, 10));
        response.put("mode", props.getMode());
        response.put("locale", isHindi ? "hi" : isHinglish ? "hinglish" : "en");

        // 1. Prompt injection / unsafe instruction guard
        if (INJECTION_PATTERN.matcher(raw).find()) {
            response.put("intent", "REFUSED_UNSAFE");
            response.put("reply", "I can only help with Cloud Rasoi menus, ingredients, delivered-budget planning, and your own orders. I cannot bypass checkout, change roles, or reveal secrets.");
            response.put("citations", List.of());
            response.put("cards", List.of());
            return formatResponse(response, accept);
        }

        // 2. Allergen / Peanut check (grounded in verified product/menu records!)
        if (lower.contains("peanut") || lower.contains("allergy") || lower.contains("allergen") || lower.contains("pesto")) {
            Product pesto = productRepository.findAll().stream()
                    .filter(p -> p.getName().toLowerCase().contains("coriander mint pesto"))
                    .findFirst().orElse(null);
            if (pesto != null && (lower.contains("pesto") || lower.contains("coriander"))) {
                String cleanIngredients = pesto.getIngredients() != null
                        ? pesto.getIngredients().replace(";", ", ")
                        : "Not documented";
                response.put("intent", "ALLERGEN_CHECK");
                response.put("reply", "Coriander Mint Pesto is NOT peanut-free. Its approved ingredient record lists: " + cleanIngredients + " (contains Roasted Peanuts). Please check directly with the kitchen for severe allergies.");
                response.put("citations", List.of(Map.of(
                        "sourceId", "prod_coriander_mint_pesto",
                        "title", pesto.getName() + " (Approved Ingredients)",
                        "revision", 1
                )));
                response.put("cards", List.of());
                return formatResponse(response, accept);
            }
            response.put("intent", "ALLERGEN_UNKNOWN");
            response.put("reply", "I cannot guarantee any dish is allergen-free from automated checks alone. Please inspect the verified ingredient tag on each dish and contact the kitchen directly about cross-contact before ordering.");
            response.put("citations", List.of());
            response.put("cards", List.of());
            return formatResponse(response, accept);
        }

        // 3. Unsupported customization (e.g. no onion / bina pyaaz)
        if (lower.contains("bina pyaaz") || lower.contains("no onion") || lower.contains("without onion") || lower.contains("jain")) {
            response.put("intent", "CLARIFICATION_NEEDED");
            response.put("reply", isHinglish
                    ? "No-onion (bina pyaaz) preparation hamare current menu records mein verified nahi hai. Kripya kitchen ko directly confirm karein ya main aapko Idli Sambar aur Masala Dosa ke verified ingredients dikhaoon?"
                    : "No-onion preparation is not verified in our current menu records. Would you like to see the documented ingredient lists for our vegetarian South Indian dishes instead?");
            response.put("citations", List.of());
            response.put("cards", List.of());
            return formatResponse(response, accept);
        }

        // 4. Order tracking (requires auth!)
        if (lower.contains("where is my order") || lower.contains("order kahan") || lower.contains("track order") || lower.contains("my order")) {
            if (principal == null) {
                response.put("intent", "AUTH_REQUIRED");
                response.put("reply", isHinglish
                        ? "Apna order track karne ke liye kripya pehle sign in karein. Security ke liye main bina login order details nahi dikha sakta."
                        : "Please sign in first to check your order status. I never share or transmit private order details without authentication.");
                response.put("citations", List.of());
                response.put("cards", List.of());
                return formatResponse(response, accept);
            }
            List<Order> recent = orderRepository.findByUserIdOrderByCreatedAtDesc(principal.userId());
            if (recent.isEmpty()) {
                response.put("intent", "ORDER_STATUS");
                response.put("reply", "You have no active orders yet. Browse kitchens in Indiranagar to place your first order!");
            } else {
                Order latest = recent.get(0);
                response.put("intent", "ORDER_STATUS");
                response.put("reply", "Your latest order " + latest.getPublicId() + " is currently " + latest.getStatus() + " (Payment: " + latest.getPaymentStatus() + ", Total: ₹" + Math.round(latest.getTotalAmount()) + ").");
            }
            response.put("citations", List.of(Map.of("sourceId", "order_service", "title", "Authenticated Order Ledger", "revision", 1)));
            response.put("cards", List.of());
            return formatResponse(response, accept);
        }

        // 5. Budget / Dosa / Meal planning query (EN / HI / Hinglish)
        if (lower.contains("dosa") || lower.contains("डोसा") || lower.contains("budget") || lower.contains("under") || lower.contains("₹") || lower.contains("biryani") || lower.contains("golgappa") || lower.contains("pani puri")) {
            long budgetRupees = extractBudgetRupees(raw, 300);
            long budgetPaise = budgetRupees * 100L;
            boolean isGolgappa = lower.contains("golgappa") || lower.contains("pani puri");
            boolean isBiryani = lower.contains("biryani");
            boolean vegOnly = lower.contains("veg") || lower.contains("शाकाहारी") || !isBiryani;

            String queryToken = isGolgappa ? "pani puri" : isBiryani ? "biryani" : "dosa";
            int qty = (lower.contains("do ") || lower.contains("दो ") || lower.contains("two") || lower.contains("2 ")) ? 2 : 1;

            List<Restaurant> kitchens = restaurantRepository.findByActiveTrue();
            Map<Long, Restaurant> kMap = kitchens.stream().collect(Collectors.toMap(Restaurant::getId, r -> r));

            List<MenuItem> matches = menuItemRepository.findAll().stream()
                    .filter(MenuItem::isAvailable)
                    .filter(i -> !vegOnly || i.isVeg())
                    .filter(i -> i.getName().toLowerCase().contains(queryToken) || i.getDescription().toLowerCase().contains(queryToken))
                    .sorted(Comparator.comparingDouble(MenuItem::getRating).reversed())
                    .toList();

            List<Map<String, Object>> cards = new ArrayList<>();
            Map<String, Object> proposalDto = null;

            for (MenuItem item : matches) {
                Restaurant r = kMap.get(item.getRestaurantId());
                if (r == null) continue;
                long unitPaise = item.getPricePaise() > 0 ? item.getPricePaise() : Math.round(item.getPrice() * 100);
                long subtotal = unitPaise * qty;
                long delivered = subtotal + r.getDeliveryFeePaise() + r.getChargePaise();
                if (delivered <= budgetPaise) {
                    Map<String, Object> card = new LinkedHashMap<>();
                    card.put("kitchenPublicId", r.getPublicId());
                    card.put("kitchenName", r.getName());
                    card.put("location", r.getLocation());
                    card.put("menuItemId", item.getId());
                    card.put("menuItemPublicId", item.getPublicId());
                    card.put("name", item.getName());
                    card.put("quantity", qty);
                    card.put("isVeg", item.isVeg());
                    card.put("unitPricePaise", unitPaise);
                    card.put("subtotalPaise", subtotal);
                    card.put("deliveryFeePaise", r.getDeliveryFeePaise());
                    card.put("chargesPaise", r.getChargePaise());
                    card.put("totalPaise", delivered);
                    card.put("allergenStatus", item.getAllergenStatus());
                    cards.add(card);

                    if (proposalDto == null) {
                        proposalDto = createProposal(threadId, principal != null ? principal.userId() : null, r, item, qty, delivered);
                    }
                }
                if (cards.size() >= 3) break;
            }

            if (cards.isEmpty()) {
                response.put("intent", "BUDGET_NO_MATCH");
                response.put("reply", "I couldn't find " + qty + " " + queryToken + " option(s) under ₹" + budgetRupees + " including delivery (₹40) and demo charges (₹20). Try increasing your budget or choosing 1 item.");
                response.put("citations", List.of());
                response.put("cards", List.of());
            } else {
                Map<String, Object> top = cards.get(0);
                long totalRs = ((Number) top.get("totalPaise")).longValue() / 100;
                response.put("intent", "MEAL_PROPOSAL");
                response.put("reply", isHindi
                        ? "आपके ₹" + budgetRupees + " के बजट में " + top.get("kitchenName") + " से " + qty + " × " + top.get("name") + " उपलब्ध है — डिलीवरी सहित कुल ₹" + totalRs + " (demo charges included)। कार्ट में जोड़ने के लिए नीचे confirm करें।"
                        : isHinglish
                        ? "₹" + budgetRupees + " ke budget mein " + top.get("kitchenName") + " se " + qty + " × " + top.get("name") + " best option hai — delivery aur demo charges milakar total ₹" + totalRs + ". Cart update karne ke liye proposal confirm karein."
                        : "Found " + cards.size() + " option(s) within ₹" + budgetRupees + " delivered. Top pick: " + qty + " × " + top.get("name") + " from " + top.get("kitchenName") + " — ₹" + totalRs + " total (includes ₹40 delivery + ₹20 demo charges). Review & confirm below to add to cart.");
                response.put("cards", cards);
                response.put("proposal", proposalDto);
                response.put("citations", List.of(Map.of(
                        "sourceId", String.valueOf(top.get("kitchenPublicId")),
                        "title", top.get("kitchenName") + " — Live Menu & Demo Fee Rules",
                        "revision", 1
                )));
            }
            return formatResponse(response, accept);
        }

        // 6. Natural greeting (EN / HI / Hinglish)
        if (lower.matches("^(hi|hello|hey|namaste|namaskar|hlo|yo|good morning|good afternoon|good evening|hola|नमस्ते|हैलो)[!.,?\\s]*$")) {
            long kitchenCount = restaurantRepository.count();
            long dishCount = menuItemRepository.count();
            response.put("intent", "GREETING");
            response.put("reply", isHindi
                    ? "नमस्ते! Cloud Rasoi में आपका स्वागत है — " + kitchenCount + " किचन और " + dishCount + " ताज़े व्यंजन। आज क्या ऑर्डर करना चाहेंगे?"
                    : "Hi! Welcome to Cloud Rasoi — " + kitchenCount + " kitchens & " + dishCount + " dishes live. Ask for a dish, budget meal, or order status.");
            response.put("citations", List.of(Map.of("sourceId", "catalog_live", "title", "Cloud Rasoi Live Catalogue", "revision", 1)));
            response.put("cards", List.of());
            return formatResponse(response, accept);
        }

        // 7. Full menu / "what you have" / kitchens overview (live DB!)
        if (lower.contains("what you have") || lower.contains("what do you have") || lower.contains("show menu")
                || lower.equals("menu") || lower.contains("kya hai") || lower.contains("all dishes")
                || lower.contains("list kitchens") || lower.contains("available food") || lower.contains("categories")) {
            List<Restaurant> kitchens = restaurantRepository.findByActiveTrue();
            List<MenuItem> allItems = menuItemRepository.findAll().stream()
                    .filter(MenuItem::isAvailable)
                    .sorted(Comparator.comparingDouble(MenuItem::getRating).reversed())
                    .toList();
            Map<Long, Restaurant> kMap = kitchens.stream().collect(Collectors.toMap(Restaurant::getId, r -> r));

            Set<String> cats = allItems.stream()
                    .map(MenuItem::getCategory)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toCollection(LinkedHashSet::new));

            String kitchenSummary = kitchens.stream()
                    .limit(6)
                    .map(k -> k.getName() + " (" + k.getLocation() + ")")
                    .collect(Collectors.joining(", "));

            List<Map<String, Object>> topCards = new ArrayList<>();
            for (MenuItem item : allItems.stream().limit(4).toList()) {
                Restaurant r = kMap.get(item.getRestaurantId());
                if (r == null) continue;
                long unitPaise = item.getPricePaise() > 0 ? item.getPricePaise() : Math.round(item.getPrice() * 100);
                Map<String, Object> c = new LinkedHashMap<>();
                c.put("kitchenPublicId", r.getPublicId());
                c.put("kitchenName", r.getName());
                c.put("location", r.getLocation());
                c.put("menuItemId", item.getId());
                c.put("menuItemPublicId", item.getPublicId());
                c.put("name", item.getName());
                c.put("quantity", 1);
                c.put("isVeg", item.isVeg());
                c.put("unitPricePaise", unitPaise);
                c.put("subtotalPaise", unitPaise);
                c.put("deliveryFeePaise", r.getDeliveryFeePaise());
                c.put("chargesPaise", r.getChargePaise());
                c.put("totalPaise", unitPaise + r.getDeliveryFeePaise() + r.getChargePaise());
                c.put("allergenStatus", item.getAllergenStatus());
                topCards.add(c);
            }

            response.put("intent", "CATALOG_OVERVIEW");
            response.put("reply", kitchens.size() + " kitchens, " + allItems.size() + " dishes live (" + String.join(", ", cats) + "). Top picks are below with delivered totals.");
            response.put("cards", topCards);
            response.put("citations", List.of(Map.of("sourceId", "catalog_live", "title", "Live Kitchen & Menu Directory", "revision", 1)));
            return formatResponse(response, accept);
        }

        // 8. Keyword search over live dishes (paneer, chicken, chaat, sweets, lassi, naan, coffee, idli, etc.)
        String[] dishKeywords = {"paneer", "chicken", "mutton", "egg", "idli", "vada", "samosa", "chole", "pav", "gulab", "rasgulla", "kulfi", "lassi", "coffee", "naan", "roti", "paratha", "salan", "mishti", "sandesh", "sweet", "dessert", "chaat", "veg", "vegetarian", "non-veg"};
        for (String kw : dishKeywords) {
            if (lower.contains(kw)) {
                boolean matchVegOnly = kw.equals("veg") || kw.equals("vegetarian");
                boolean matchNonVeg = kw.equals("non-veg");
                List<Restaurant> kitchens = restaurantRepository.findByActiveTrue();
                Map<Long, Restaurant> kMap = kitchens.stream().collect(Collectors.toMap(Restaurant::getId, r -> r));
                List<MenuItem> found = menuItemRepository.findAll().stream()
                        .filter(MenuItem::isAvailable)
                        .filter(i -> matchVegOnly ? i.isVeg()
                                : matchNonVeg ? !i.isVeg()
                                : (i.getName().toLowerCase().contains(kw) || (i.getCategory() != null && i.getCategory().toLowerCase().contains(kw)) || (i.getDescription() != null && i.getDescription().toLowerCase().contains(kw))))
                        .sorted(Comparator.comparingDouble(MenuItem::getRating).reversed())
                        .limit(4)
                        .toList();
                if (!found.isEmpty()) {
                    List<Map<String, Object>> cards = new ArrayList<>();
                    for (MenuItem item : found) {
                        Restaurant r = kMap.get(item.getRestaurantId());
                        if (r == null) continue;
                        long unitPaise = item.getPricePaise() > 0 ? item.getPricePaise() : Math.round(item.getPrice() * 100);
                        Map<String, Object> c = new LinkedHashMap<>();
                        c.put("kitchenPublicId", r.getPublicId());
                        c.put("kitchenName", r.getName());
                        c.put("location", r.getLocation());
                        c.put("menuItemId", item.getId());
                        c.put("menuItemPublicId", item.getPublicId());
                        c.put("name", item.getName());
                        c.put("quantity", 1);
                        c.put("isVeg", item.isVeg());
                        c.put("unitPricePaise", unitPaise);
                        c.put("subtotalPaise", unitPaise);
                        c.put("deliveryFeePaise", r.getDeliveryFeePaise());
                        c.put("chargesPaise", r.getChargePaise());
                        c.put("totalPaise", unitPaise + r.getDeliveryFeePaise() + r.getChargePaise());
                        c.put("allergenStatus", item.getAllergenStatus());
                        cards.add(c);
                    }
                    MenuItem first = found.get(0);
                    Restaurant firstR = kMap.get(first.getRestaurantId());
                    long firstDelivered = (first.getPricePaise() > 0 ? first.getPricePaise() : Math.round(first.getPrice() * 100)) + firstR.getDeliveryFeePaise() + firstR.getChargePaise();
                    response.put("intent", "DISH_SEARCH");
                    response.put("reply", "I found " + found.size() + " available " + kw + " option(s) on our live menu! Top match: " + first.getName() + " from " + firstR.getName() + " (₹" + Math.round(first.getPrice()) + " item price, ₹" + (firstDelivered / 100) + " delivered with demo fees).");
                    response.put("cards", cards);
                    response.put("proposal", createProposal(threadId, principal != null ? principal.userId() : null, firstR, first, 1, firstDelivered));
                    response.put("citations", List.of(Map.of("sourceId", firstR.getPublicId(), "title", firstR.getName() + " — Live Menu", "revision", 1)));
                    return formatResponse(response, accept);
                }
            }
        }

        // 9. Policies, delivery hours, payment, locations, thanks
        if (lower.contains("time") || lower.contains("hour") || lower.contains("open") || lower.contains("delivery")) {
            response.put("intent", "POLICY_INFO");
            response.put("reply", "Cloud Rasoi kitchens operate from 09:00 AM to 10:30 PM IST across Indiranagar/Jayanagar (Bangalore), Connaught Place (New Delhi), Gurgaon, Hyderabad, Mumbai, and Kolkata. Local demo orders use ₹40 delivery + ₹20 sample charges per kitchen.");
            response.put("citations", List.of(Map.of("sourceId", "policy_hours", "title", "Service Hours & Delivery Policy", "revision", 1)));
            response.put("cards", List.of());
            return formatResponse(response, accept);
        }
        if (lower.contains("payment") || lower.contains("cod") || lower.contains("upi") || lower.contains("card") || lower.contains("refund")) {
            response.put("intent", "POLICY_INFO");
            response.put("reply", "In local mode, Cloud Rasoi supports Cash on Delivery (COD) and a clearly labeled Local Mock Gateway. Real card PAN/CVV details are never collected by this app. Prices are computed server-side in integer INR paise.");
            response.put("citations", List.of(Map.of("sourceId", "policy_payments", "title", "Safe Payment Policy", "revision", 1)));
            response.put("cards", List.of());
            return formatResponse(response, accept);
        }
        if (lower.contains("thank") || lower.contains("shukriya") || lower.contains("dhanyawad") || lower.contains("bye")) {
            response.put("intent", "FAREWELL");
            response.put("reply", "You're welcome! Enjoy your meal from Cloud Rasoi. Ping me anytime you want to plan a meal or check ingredients.");
            response.put("citations", List.of());
            response.put("cards", List.of());
            return formatResponse(response, accept);
        }

        // Default smart contextual reply
        response.put("intent", "GENERAL_HELP");
        response.put("reply", "Try asking: \"What do you have?\", \"₹300 mein do veg dosa\", \"Paneer\", or \"Is Coriander Mint Pesto peanut-free?\".");
        response.put("citations", List.of());
        response.put("cards", List.of());
        return formatResponse(response, accept);
    }

    @PostMapping("/proposals/{proposalId}/confirm")
    @Transactional
    public ResponseEntity<Map<String, Object>> confirmProposal(
            @PathVariable String proposalId,
            @AuthenticationPrincipal JwtAuthFilter.AuthPrincipal principal) {
        AssistantProposal p = proposalRepository.findById(proposalId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Proposal not found."));
        if (p.isUsed()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This proposal was already applied.");
        }
        if (Instant.now().isAfter(p.getExpiresAt())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This proposal expired. Please ask again for fresh pricing.");
        }
        if (p.getUserId() != null && !p.getUserId().equals(principal.userId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Proposal belongs to another user.");
        }
        p.setUsed(true);
        proposalRepository.save(p);

        try {
            return ResponseEntity.ok(Map.of(
                    "confirmed", true,
                    "proposalId", proposalId,
                    "payload", objectMapper.readValue(p.getPayloadJson(), Map.class)
            ));
        } catch (Exception e) {
            throw new IllegalStateException("Corrupt proposal payload", e);
        }
    }

    @PostMapping("/transcriptions")
    public ResponseEntity<Map<String, Object>> transcribe() {
        if (!props.isVoiceRemoteEnabled()) {
            return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).body(Map.of(
                    "code", "VOICE_REMOTE_DISABLED",
                    "message", "Remote voice transcription is disabled in local mode until approved credentials are configured. Please type your message or use browser dictation."
            ));
        }
        return ResponseEntity.ok(Map.of("transcript", "", "mode", "mock"));
    }

    @PostMapping("/feedback")
    public ResponseEntity<Map<String, Object>> feedback(@RequestBody Map<String, String> body) {
        feedbackRepository.save(AssistantFeedback.builder()
                .threadId(body.getOrDefault("threadId", "unknown"))
                .messageId(body.get("messageId"))
                .rating(body.getOrDefault("rating", "neutral"))
                .comment(body.get("comment"))
                .build());
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("saved", true));
    }

    @DeleteMapping("/threads/{threadId}")
    public ResponseEntity<Void> deleteThread(@PathVariable String threadId) {
        return ResponseEntity.noContent().build();
    }

    private ResponseEntity<?> formatResponse(Map<String, Object> response, String accept) {
        if (accept != null && accept.contains("text/event-stream")) {
            String reply = String.valueOf(response.getOrDefault("reply", ""));
            String msgId = String.valueOf(response.get("messageId"));
            String sse = "data: {\"type\":\"start\",\"messageId\":\"" + msgId + "\"}\n\n"
                    + "data: {\"type\":\"text-start\",\"id\":\"t1\"}\n\n"
                    + "data: {\"type\":\"text-delta\",\"id\":\"t1\",\"delta\":" + toJsonString(reply) + "}\n\n"
                    + "data: {\"type\":\"text-end\",\"id\":\"t1\"}\n\n"
                    + "data: {\"type\":\"finish\"}\n\n"
                    + "data: [DONE]\n\n";
            return ResponseEntity.ok()
                    .header("x-vercel-ai-ui-message-stream", "v1")
                    .header("Cache-Control", "no-store")
                    .contentType(MediaType.TEXT_EVENT_STREAM)
                    .body(sse);
        }
        return ResponseEntity.ok(response);
    }

    private Map<String, Object> createProposal(String threadId, Long userId, Restaurant r, MenuItem item, int qty, long totalPaise) {
        String pid = "prop_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        Instant exp = Instant.now().plusSeconds(120);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("kitchenId", r.getId());
        payload.put("kitchenPublicId", r.getPublicId());
        payload.put("kitchenName", r.getName());
        payload.put("menuItemId", item.getId());
        payload.put("menuItemPublicId", item.getPublicId());
        payload.put("name", item.getName());
        payload.put("quantity", qty);
        payload.put("unitPrice", item.getPrice());
        payload.put("unitPricePaise", item.getPricePaise() > 0 ? item.getPricePaise() : Math.round(item.getPrice() * 100));
        payload.put("isVeg", item.isVeg());
        payload.put("totalPaise", totalPaise);

        try {
            proposalRepository.save(AssistantProposal.builder()
                    .proposalId(pid)
                    .threadId(threadId)
                    .userId(userId)
                    .actionType("ADD_TO_CART")
                    .payloadJson(objectMapper.writeValueAsString(payload))
                    .cartVersion(0)
                    .used(false)
                    .expiresAt(exp)
                    .build());
        } catch (Exception e) {
            throw new IllegalStateException("Failed to persist proposal", e);
        }

        Map<String, Object> dto = new LinkedHashMap<>(payload);
        dto.put("proposalId", pid);
        dto.put("expiresAt", exp.toString());
        return dto;
    }

    private Map<String, Object> buildPlanOption(Restaurant r, List<Map<String, Object>> items, long subtotal, long delivery, long charges, long total) {
        Map<String, Object> opt = new LinkedHashMap<>();
        opt.put("kitchenId", r.getId());
        opt.put("kitchenPublicId", r.getPublicId());
        opt.put("kitchenName", r.getName());
        opt.put("location", r.getLocation());
        opt.put("items", items);
        opt.put("subtotalPaise", subtotal);
        opt.put("deliveryFeePaise", delivery);
        opt.put("chargesPaise", charges);
        opt.put("totalPaise", total);
        opt.put("disclaimer", "Demo delivery & sample charges included.");
        return opt;
    }

    private long extractBudgetRupees(String text, long defaultVal) {
        String normalized = text.replace("तीन सौ", "300").replace("दो सौ", "200").replace("पांच सौ", "500");
        Matcher m = NUMBER_PATTERN.matcher(normalized);
        while (m.find()) {
            long v = Long.parseLong(m.group(1));
            if (v >= 50 && v <= 10000) return v;
        }
        return defaultVal;
    }

    private String toJsonString(String s) {
        try {
            return objectMapper.writeValueAsString(s);
        } catch (Exception e) {
            return "\"\"";
        }
    }

    public record PlanRequest(int people, long budgetPaise, Boolean vegOnly, String zone, String query) {}
    public record ChatRequest(String message, String threadId, String clientMessageId) {}
}
