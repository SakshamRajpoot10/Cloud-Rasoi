package com.palais.ordering;

import com.fasterxml.jackson.core.type.TypeReference;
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
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

@RestController
@RequestMapping("/api/v1")
public class OrderV1Controller {

    private static final Map<String, Set<String>> ALLOWED_TRANSITIONS = Map.of(
        "PLACED", Set.of("ACCEPTED", "REJECTED", "CANCELLED"),
        "ACCEPTED", Set.of("PREPARING", "CANCELLED"),
        "PREPARING", Set.of("READY"),
        "READY", Set.of("PICKED_UP"),
        "PICKED_UP", Set.of("OUT_FOR_DELIVERY"),
        "OUT_FOR_DELIVERY", Set.of("DELIVERED", "EXCEPTION"),
        "EXCEPTION", Set.of("OUT_FOR_DELIVERY", "CANCELLED")
    );

    private final RestaurantRepository restaurantRepository;
    private final MenuItemRepository menuItemRepository;
    private final UserAddressRepository addressRepository;
    private final QuoteRepository quoteRepository;
    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final OrderEventRepository orderEventRepository;
    private final OutboxEventRepository outboxEventRepository;
    private final IdempotencyRepository idempotencyRepository;
    private final PaymentAttemptRepository paymentAttemptRepository;
    private final ObjectMapper objectMapper = new ObjectMapper();

    private final Map<Long, List<SseEmitter>> emitters = new ConcurrentHashMap<>();

    public OrderV1Controller(
            RestaurantRepository restaurantRepository,
            MenuItemRepository menuItemRepository,
            UserAddressRepository addressRepository,
            QuoteRepository quoteRepository,
            OrderRepository orderRepository,
            OrderItemRepository orderItemRepository,
            OrderEventRepository orderEventRepository,
            OutboxEventRepository outboxEventRepository,
            IdempotencyRepository idempotencyRepository,
            PaymentAttemptRepository paymentAttemptRepository) {
        this.restaurantRepository = restaurantRepository;
        this.menuItemRepository = menuItemRepository;
        this.addressRepository = addressRepository;
        this.quoteRepository = quoteRepository;
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
        this.orderEventRepository = orderEventRepository;
        this.outboxEventRepository = outboxEventRepository;
        this.idempotencyRepository = idempotencyRepository;
        this.paymentAttemptRepository = paymentAttemptRepository;
    }

    @PostMapping("/quotes")
    @Transactional
    public ResponseEntity<Map<String, Object>> createQuote(
            @AuthenticationPrincipal JwtAuthFilter.AuthPrincipal principal,
            @RequestBody QuoteRequest req) {
        if (req.items() == null || req.items().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cart cannot be empty.");
        }
        Restaurant kitchen = restaurantRepository.findByPublicId(req.kitchenId())
                .or(() -> {
                    try { return restaurantRepository.findById(Long.parseLong(req.kitchenId())); }
                    catch (Exception e) { return Optional.empty(); }
                })
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Kitchen not found."));

        String deliveryAddress = req.deliveryAddress();
        if (req.addressId() != null) {
            UserAddress addr = addressRepository.findById(req.addressId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Address not found."));
            if (!addr.getUserId().equals(principal.userId())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Address does not belong to you.");
            }
            deliveryAddress = addr.getAddressLine();
        }
        if (deliveryAddress == null || deliveryAddress.trim().length() < 5) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Please select or enter a delivery address.");
        }

        long subtotalPaise = 0L;
        List<Map<String, Object>> quotedItems = new ArrayList<>();
        for (QuoteLineReq line : req.items()) {
            if (line.quantity() <= 0 || line.quantity() > 50) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Quantity must be between 1 and 50.");
            }
            MenuItem item = menuItemRepository.findByPublicId(line.menuItemId())
                    .or(() -> {
                        try { return menuItemRepository.findById(Long.parseLong(line.menuItemId())); }
                        catch (Exception e) { return Optional.empty(); }
                    })
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Menu item not found: " + line.menuItemId()));

            if (!item.getRestaurantId().equals(kitchen.getId())) {
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "All items in a quote must come from the same kitchen.");
            }
            if (!item.isAvailable() || item.getStockQty() < line.quantity()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, item.getName() + " is currently sold out or insufficient stock.");
            }
            long unitPaise = item.getPricePaise() > 0 ? item.getPricePaise() : Math.round(item.getPrice() * 100);
            long lineTotalPaise = Math.multiplyExact(unitPaise, (long) line.quantity());
            subtotalPaise = Math.addExact(subtotalPaise, lineTotalPaise);

            Map<String, Object> qLine = new LinkedHashMap<>();
            qLine.put("menuItemId", item.getId());
            qLine.put("publicId", item.getPublicId());
            qLine.put("name", item.getName());
            qLine.put("quantity", line.quantity());
            qLine.put("unitPricePaise", unitPaise);
            qLine.put("lineTotalPaise", lineTotalPaise);
            qLine.put("isVeg", item.isVeg());
            quotedItems.add(qLine);
        }

        long deliveryFeePaise = kitchen.getDeliveryFeePaise();
        long chargesPaise = kitchen.getChargePaise();
        long totalPaise = Math.addExact(Math.addExact(subtotalPaise, deliveryFeePaise), chargesPaise);
        String quoteId = "qt_" + UUID.randomUUID().toString().replace("-", "").substring(0, 14);
        Instant expiresAt = Instant.now().plusSeconds(600);

        try {
            QuoteEntity entity = QuoteEntity.builder()
                    .quoteId(quoteId)
                    .userId(principal.userId())
                    .kitchenPublicId(kitchen.getPublicId())
                    .addressId(req.addressId())
                    .deliveryAddress(deliveryAddress.trim())
                    .subtotalPaise(subtotalPaise)
                    .deliveryFeePaise(deliveryFeePaise)
                    .chargesPaise(chargesPaise)
                    .discountPaise(0L)
                    .totalPaise(totalPaise)
                    .currency("INR")
                    .itemsJson(objectMapper.writeValueAsString(quotedItems))
                    .consumed(false)
                    .expiresAt(expiresAt)
                    .build();
            quoteRepository.save(entity);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to persist quote", e);
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("quoteId", quoteId);
        res.put("kitchenId", kitchen.getPublicId());
        res.put("kitchenName", kitchen.getName());
        res.put("deliveryAddress", deliveryAddress.trim());
        res.put("items", quotedItems);
        res.put("subtotalPaise", subtotalPaise);
        res.put("deliveryFeePaise", deliveryFeePaise);
        res.put("chargesPaise", chargesPaise);
        res.put("discountPaise", 0L);
        res.put("totalPaise", totalPaise);
        res.put("currency", "INR");
        res.put("expiresAt", expiresAt.toString());
        res.put("disclaimer", "Demo delivery & sample charges only.");
        return ResponseEntity.status(HttpStatus.CREATED).body(res);
    }

    @PostMapping("/orders")
    @Transactional
    public ResponseEntity<Map<String, Object>> placeOrder(
            @AuthenticationPrincipal JwtAuthFilter.AuthPrincipal principal,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestBody PlaceOrderRequest req) {
        if (idempotencyKey == null || idempotencyKey.trim().length() < 8) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Idempotency-Key header is required.");
        }
        String method = req.paymentMethod() != null ? req.paymentMethod().trim().toUpperCase() : "";
        if (!Set.of("COD", "MOCK_GATEWAY").contains(method)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Allowed payment methods are COD or MOCK_GATEWAY.");
        }

        String reqHash = sha256(req.quoteId() + "|" + method + "|" + principal.userId());
        Optional<IdempotencyRecord> existing = idempotencyRepository
                .findByActorUserIdAndOperationAndIdempotencyKey(principal.userId(), "PLACE_ORDER", idempotencyKey.trim());
        if (existing.isPresent()) {
            IdempotencyRecord rec = existing.get();
            if (!rec.getRequestHash().equals(reqHash)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Idempotency-Key reused with different request parameters.");
            }
            try {
                Map<String, Object> body = objectMapper.readValue(rec.getResponseBody(), new TypeReference<>() {});
                return ResponseEntity.status(rec.getResponseStatus()).body(body);
            } catch (Exception e) {
                throw new IllegalStateException("Failed to deserialize idempotent response", e);
            }
        }

        QuoteEntity quote = quoteRepository.findById(req.quoteId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Quote not found."));
        if (!quote.getUserId().equals(principal.userId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This quote belongs to another account.");
        }
        if (quote.isConsumed()) {
            Optional<Order> already = orderRepository.findByQuoteId(quote.getQuoteId());
            if (already.isPresent()) {
                return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of(
                        "code", "QUOTE_ALREADY_USED",
                        "message", "This quote has already been converted into an order.",
                        "orderId", already.get().getPublicId()
                ));
            }
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Quote already consumed.");
        }
        if (Instant.now().isAfter(quote.getExpiresAt())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Quote expired. Please request a fresh quote.");
        }

        List<Map<String, Object>> quotedLines;
        try {
            quotedLines = objectMapper.readValue(quote.getItemsJson(), new TypeReference<>() {});
        } catch (Exception e) {
            throw new IllegalStateException("Corrupt quote lines", e);
        }

        // Validate & decrement stock atomically
        for (Map<String, Object> line : quotedLines) {
            Long itemId = ((Number) line.get("menuItemId")).longValue();
            int qty = ((Number) line.get("quantity")).intValue();
            MenuItem mi = menuItemRepository.findById(itemId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Menu item no longer available."));
            if (!mi.isAvailable() || mi.getStockQty() < qty) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, mi.getName() + " ran out of stock.");
            }
            mi.setStockQty(mi.getStockQty() - qty);
            menuItemRepository.save(mi);
        }

        quote.setConsumed(true);
        quoteRepository.save(quote);

        String publicId = "ord_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        String paymentStatus = "COD".equals(method) ? "CASH_DUE" : "MOCK_CAPTURED";
        String txRef = ("COD".equals(method) ? "COD-" : "MOCK-") + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

        Order order = orderRepository.save(Order.builder()
                .publicId(publicId)
                .userId(principal.userId())
                .kitchenPublicId(quote.getKitchenPublicId())
                .customerName(principal.username())
                .address(quote.getDeliveryAddress())
                .subtotalPaise(quote.getSubtotalPaise())
                .deliveryFeePaise(quote.getDeliveryFeePaise())
                .chargesPaise(quote.getChargesPaise())
                .totalPaise(quote.getTotalPaise())
                .totalAmount(quote.getTotalPaise() / 100.0)
                .currency("INR")
                .status("PLACED")
                .paymentMethod(method)
                .paymentStatus(paymentStatus)
                .transactionId(txRef)
                .quoteId(quote.getQuoteId())
                .build());

        List<OrderItem> savedItems = new ArrayList<>();
        for (Map<String, Object> line : quotedLines) {
            long unitPaise = ((Number) line.get("unitPricePaise")).longValue();
            OrderItem oi = orderItemRepository.save(OrderItem.builder()
                    .orderId(order.getId())
                    .menuItemId(((Number) line.get("menuItemId")).longValue())
                    .name(String.valueOf(line.get("name")))
                    .quantity(((Number) line.get("quantity")).intValue())
                    .pricePaise(unitPaise)
                    .price(unitPaise / 100.0)
                    .isVeg(Boolean.TRUE.equals(line.get("isVeg")))
                    .build());
            savedItems.add(oi);
        }

        paymentAttemptRepository.save(PaymentAttempt.builder()
                .orderId(order.getId())
                .provider("COD".equals(method) ? "COD" : "LOCAL_MOCK_GATEWAY")
                .merchantRef(txRef)
                .amountPaise(quote.getTotalPaise())
                .currency("INR")
                .status(paymentStatus)
                .build());

        OrderEvent ev = appendEvent(order, null, "PLACED", principal.userId(), principal.role(), "Order placed via " + method);
        Map<String, Object> responseBody = toOrderDto(order, savedItems, List.of(toEventDto(ev)));

        try {
            idempotencyRepository.save(IdempotencyRecord.builder()
                    .actorUserId(principal.userId())
                    .operation("PLACE_ORDER")
                    .idempotencyKey(idempotencyKey.trim())
                    .requestHash(reqHash)
                    .responseStatus(HttpStatus.CREATED.value())
                    .responseBody(objectMapper.writeValueAsString(responseBody))
                    .build());
        } catch (Exception e) {
            throw new IllegalStateException("Failed to persist idempotency record", e);
        }

        return ResponseEntity.status(HttpStatus.CREATED).body(responseBody);
    }

    @GetMapping("/me/orders")
    public List<Map<String, Object>> myOrders(@AuthenticationPrincipal JwtAuthFilter.AuthPrincipal principal) {
        return orderRepository.findByUserIdOrderByCreatedAtDesc(principal.userId()).stream()
                .map(o -> toOrderDto(o, orderItemRepository.findByOrderId(o.getId()),
                        orderEventRepository.findByOrderIdOrderBySequenceNumAsc(o.getId()).stream().map(this::toEventDto).toList()))
                .toList();
    }

    @GetMapping("/orders/{id}")
    public Map<String, Object> getOrder(
            @PathVariable String id,
            @AuthenticationPrincipal JwtAuthFilter.AuthPrincipal principal) {
        Order order = resolveOrder(id);
        enforceOrderReadAccess(order, principal);
        List<OrderItem> items = orderItemRepository.findByOrderId(order.getId());
        List<Map<String, Object>> events = orderEventRepository.findByOrderIdOrderBySequenceNumAsc(order.getId())
                .stream().map(this::toEventDto).toList();
        return toOrderDto(order, items, events);
    }

    @PostMapping("/orders/{id}/transitions")
    @Transactional
    public Map<String, Object> transitionOrder(
            @PathVariable String id,
            @RequestBody TransitionRequest req,
            @AuthenticationPrincipal JwtAuthFilter.AuthPrincipal principal) {
        Order order = resolveOrder(id);
        String target = req.status() != null ? req.status().trim().toUpperCase() : "";
        String current = order.getStatus() != null ? order.getStatus().toUpperCase() : "PLACED";

        Set<String> allowed = ALLOWED_TRANSITIONS.getOrDefault(current, Set.of());
        if (!allowed.contains(target)) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Transition from " + current + " to " + target + " is not allowed.");
        }

        // Strict actor authorization
        boolean isOwner = order.getUserId() != null && order.getUserId().equals(principal.userId());
        boolean isAdmin = "ADMIN".equals(principal.role());
        boolean isKitchen = "KITCHEN_MANAGER".equals(principal.role())
                && (principal.assignedKitchenId() == null || principal.assignedKitchenId().equals(order.getKitchenPublicId()));
        boolean isDispatch = "DISPATCHER".equals(principal.role());
        boolean isRider = "RIDER".equals(principal.role())
                && (order.getAssignedRiderId() == null || order.getAssignedRiderId().equals(principal.userId()));

        if (Set.of("ACCEPTED", "REJECTED", "PREPARING", "READY").contains(target) && !(isKitchen || isAdmin)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only assigned kitchen staff can transition to " + target);
        }
        if (Set.of("PICKED_UP", "OUT_FOR_DELIVERY", "DELIVERED", "EXCEPTION").contains(target) && !(isRider || isDispatch || isAdmin)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only assigned courier or dispatcher can transition to " + target);
        }
        if ("CANCELLED".equals(target) && !(isOwner || isDispatch || isAdmin)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not authorized to cancel this order.");
        }

        order.setStatus(target);
        if ("DELIVERED".equals(target) && "COD".equals(order.getPaymentMethod()) && Boolean.TRUE.equals(req.cashCollected())) {
            order.setPaymentStatus("CASH_COLLECTED");
        }
        if ("REJECTED".equals(target) || "CANCELLED".equals(target)) {
            // Release reserved stock once
            List<OrderItem> items = orderItemRepository.findByOrderId(order.getId());
            for (OrderItem oi : items) {
                menuItemRepository.findById(oi.getMenuItemId()).ifPresent(mi -> {
                    mi.setStockQty(mi.getStockQty() + oi.getQuantity());
                    menuItemRepository.save(mi);
                });
            }
        }
        Order saved = orderRepository.save(order);
        OrderEvent ev = appendEvent(saved, current, target, principal.userId(), principal.role(),
                req.note() != null ? req.note() : "Status updated to " + target);
        broadcastEvent(saved.getId(), ev);

        return toOrderDto(saved, orderItemRepository.findByOrderId(saved.getId()),
                orderEventRepository.findByOrderIdOrderBySequenceNumAsc(saved.getId()).stream().map(this::toEventDto).toList());
    }

    @GetMapping(value = "/orders/{id}/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamOrderEvents(
            @PathVariable String id,
            @AuthenticationPrincipal JwtAuthFilter.AuthPrincipal principal) {
        Order order = resolveOrder(id);
        enforceOrderReadAccess(order, principal);

        SseEmitter emitter = new SseEmitter(75_000L);
        emitters.computeIfAbsent(order.getId(), k -> new CopyOnWriteArrayList<>()).add(emitter);
        emitter.onCompletion(() -> removeEmitter(order.getId(), emitter));
        emitter.onTimeout(() -> removeEmitter(order.getId(), emitter));
        emitter.onError(e -> removeEmitter(order.getId(), emitter));

        try {
            List<OrderEvent> history = orderEventRepository.findByOrderIdOrderBySequenceNumAsc(order.getId());
            for (OrderEvent ev : history) {
                emitter.send(SseEmitter.event().id(String.valueOf(ev.getSequenceNum())).name("order-event").data(toEventDto(ev)));
            }
        } catch (Exception e) {
            emitter.complete();
        }
        return emitter;
    }

    @GetMapping("/operations/orders")
    public List<Map<String, Object>> operationsOrders(@AuthenticationPrincipal JwtAuthFilter.AuthPrincipal principal) {
        List<Order> orders;
        if ("KITCHEN_MANAGER".equals(principal.role()) && principal.assignedKitchenId() != null) {
            orders = orderRepository.findByKitchenPublicIdOrderByCreatedAtDesc(principal.assignedKitchenId());
        } else if ("RIDER".equals(principal.role())) {
            orders = orderRepository.findAllByOrderByCreatedAtDesc().stream()
                    .filter(o -> Set.of("READY", "PICKED_UP", "OUT_FOR_DELIVERY").contains(o.getStatus())
                            || principal.userId().equals(o.getAssignedRiderId()))
                    .toList();
        } else {
            orders = orderRepository.findAllByOrderByCreatedAtDesc();
        }
        return orders.stream()
                .map(o -> toOrderDto(o, orderItemRepository.findByOrderId(o.getId()),
                        orderEventRepository.findByOrderIdOrderBySequenceNumAsc(o.getId()).stream().map(this::toEventDto).toList()))
                .toList();
    }

    private OrderEvent appendEvent(Order order, String from, String to, Long actorId, String role, String note) {
        long seq = orderEventRepository.countByOrderId(order.getId()) + 1;
        OrderEvent ev = orderEventRepository.save(OrderEvent.builder()
                .orderId(order.getId()).sequenceNum(seq).fromStatus(from).toStatus(to)
                .actorUserId(actorId).actorRole(role).note(note).build());
        outboxEventRepository.save(OutboxEvent.builder()
                .aggregateType("ORDER").aggregateId(order.getPublicId()).eventType("ORDER_" + to)
                .payloadJson("{\"orderId\":\"" + order.getPublicId() + "\",\"status\":\"" + to + "\",\"seq\":" + seq + "}")
                .status("PENDING").attempts(0).nextAttemptAt(Instant.now()).build());
        return ev;
    }

    private void broadcastEvent(Long orderId, OrderEvent ev) {
        List<SseEmitter> list = emitters.get(orderId);
        if (list == null) return;
        for (SseEmitter emitter : list) {
            try {
                emitter.send(SseEmitter.event().id(String.valueOf(ev.getSequenceNum())).name("order-event").data(toEventDto(ev)));
            } catch (Exception e) {
                removeEmitter(orderId, emitter);
            }
        }
    }

    private void removeEmitter(Long orderId, SseEmitter emitter) {
        List<SseEmitter> list = emitters.get(orderId);
        if (list != null) list.remove(emitter);
    }

    private Order resolveOrder(String id) {
        return orderRepository.findByPublicId(id)
                .or(() -> {
                    try { return orderRepository.findById(Long.parseLong(id)); }
                    catch (Exception e) { return Optional.empty(); }
                })
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found."));
    }

    private void enforceOrderReadAccess(Order order, JwtAuthFilter.AuthPrincipal principal) {
        boolean isOwner = order.getUserId() != null && order.getUserId().equals(principal.userId());
        boolean isStaff = Set.of("KITCHEN_MANAGER", "DISPATCHER", "RIDER", "ADMIN").contains(principal.role());
        if (!isOwner && !isStaff) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You do not have access to this order.");
        }
    }

    private Map<String, Object> toOrderDto(Order o, List<OrderItem> items, List<Map<String, Object>> events) {
        Map<String, Object> dto = new LinkedHashMap<>();
        dto.put("id", o.getId());
        dto.put("publicId", o.getPublicId());
        dto.put("kitchenPublicId", o.getKitchenPublicId());
        dto.put("customerName", o.getCustomerName());
        dto.put("address", o.getAddress());
        dto.put("subtotalPaise", o.getSubtotalPaise());
        dto.put("deliveryFeePaise", o.getDeliveryFeePaise());
        dto.put("chargesPaise", o.getChargesPaise());
        dto.put("totalPaise", o.getTotalPaise() != null ? o.getTotalPaise() : Math.round(o.getTotalAmount() * 100));
        dto.put("totalAmount", o.getTotalAmount());
        dto.put("currency", o.getCurrency());
        dto.put("status", o.getStatus());
        dto.put("paymentMethod", o.getPaymentMethod());
        dto.put("paymentStatus", o.getPaymentStatus());
        dto.put("transactionId", o.getTransactionId());
        dto.put("createdAt", o.getCreatedAt() != null ? o.getCreatedAt().toString() : null);
        dto.put("items", items);
        dto.put("events", events);
        return dto;
    }

    private Map<String, Object> toEventDto(OrderEvent ev) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("seq", ev.getSequenceNum());
        m.put("fromStatus", ev.getFromStatus());
        m.put("toStatus", ev.getToStatus());
        m.put("actorRole", ev.getActorRole());
        m.put("note", ev.getNote());
        m.put("createdAt", ev.getCreatedAt() != null ? ev.getCreatedAt().toString() : null);
        return m;
    }

    private String sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return Base64.getUrlEncoder().withoutPadding().encodeToString(md.digest(input.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public record QuoteRequest(String kitchenId, Long addressId, String deliveryAddress, List<QuoteLineReq> items) {}
    public record QuoteLineReq(String menuItemId, int quantity) {}
    public record PlaceOrderRequest(String quoteId, String paymentMethod) {}
    public record TransitionRequest(String status, String note, Boolean cashCollected) {}
}
