package com.palais.catalog;

import com.palais.entity.*;
import com.palais.identity.JwtAuthFilter;
import com.palais.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1")
public class CatalogV1Controller {

    private final RestaurantRepository restaurantRepository;
    private final MenuItemRepository menuItemRepository;
    private final ProductRepository productRepository;
    private final RecipeRepository recipeRepository;

    public CatalogV1Controller(
            RestaurantRepository restaurantRepository,
            MenuItemRepository menuItemRepository,
            ProductRepository productRepository,
            RecipeRepository recipeRepository) {
        this.restaurantRepository = restaurantRepository;
        this.menuItemRepository = menuItemRepository;
        this.productRepository = productRepository;
        this.recipeRepository = recipeRepository;
    }

    @GetMapping("/kitchens")
    public Map<String, Object> listKitchens(
            @RequestParam(required = false) String zone,
            @RequestParam(required = false, defaultValue = "false") boolean vegOnly) {
        List<Restaurant> all = restaurantRepository.findByActiveTrue();
        String normZone = zone != null ? zone.trim().toLowerCase() : "";

        List<Map<String, Object>> kitchens = new ArrayList<>();
        List<Map<String, Object>> excluded = new ArrayList<>();

        for (Restaurant r : all) {
            List<MenuItem> items = menuItemRepository.findByRestaurantId(r.getId());
            boolean hasVegItem = items.stream().anyMatch(i -> i.isVeg() && i.isAvailable());
            boolean matchesZone = normZone.isEmpty() || normZone.equals("all")
                    || (r.getLocation() != null && r.getLocation().toLowerCase().contains(normZone))
                    || (r.getServiceZone() != null && r.getServiceZone().toLowerCase().contains(normZone));

            // Allow city token fallback e.g. "Indiranagar, Bangalore" matches "bangalore" or "indiranagar"
            if (!matchesZone && normZone.contains(",")) {
                for (String token : normZone.split(",")) {
                    String t = token.trim();
                    if (t.length() >= 3 && r.getLocation() != null && r.getLocation().toLowerCase().contains(t)) {
                        matchesZone = true;
                        break;
                    }
                }
            }

            if (!matchesZone) {
                excluded.add(Map.of("id", r.getPublicId() != null ? r.getPublicId() : String.valueOf(r.getId()), "name", r.getName(), "reason", "OUT_OF_ZONE"));
                continue;
            }
            if (vegOnly && !hasVegItem) {
                excluded.add(Map.of("id", r.getPublicId() != null ? r.getPublicId() : String.valueOf(r.getId()), "name", r.getName(), "reason", "NO_VEG_ITEMS"));
                continue;
            }
            kitchens.add(toKitchenDto(r, items));
        }

        return Map.of(
                "kitchens", kitchens,
                "excludedCount", excluded.size(),
                "excluded", excluded,
                "appliedFilters", Map.of("zone", normZone, "vegOnly", vegOnly)
        );
    }

    @GetMapping("/kitchens/{id}")
    public Map<String, Object> getKitchen(@PathVariable String id) {
        Restaurant r = resolveKitchen(id);
        List<MenuItem> items = menuItemRepository.findByRestaurantId(r.getId());
        return toKitchenDto(r, items);
    }

    @GetMapping("/kitchens/{id}/menu")
    public List<Map<String, Object>> getMenu(@PathVariable String id) {
        Restaurant r = resolveKitchen(id);
        return menuItemRepository.findByRestaurantId(r.getId()).stream()
                .map(i -> toItemDto(i, r))
                .toList();
    }

    @PatchMapping("/kitchens/{id}/items/{itemId}")
    public Map<String, Object> updateItemAvailability(
            @PathVariable String id,
            @PathVariable String itemId,
            @RequestBody Map<String, Object> body,
            @AuthenticationPrincipal JwtAuthFilter.AuthPrincipal principal) {
        Restaurant r = resolveKitchen(id);
        if ("KITCHEN_MANAGER".equals(principal.role())
                && principal.assignedKitchenId() != null
                && !principal.assignedKitchenId().equals(r.getPublicId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only update your assigned kitchen.");
        }
        MenuItem item = resolveMenuItem(itemId);
        if (!item.getRestaurantId().equals(r.getId())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Menu item does not belong to this kitchen.");
        }
        if (body.containsKey("available")) {
            item.setAvailable(Boolean.parseBoolean(String.valueOf(body.get("available"))));
        }
        if (body.containsKey("stockQty")) {
            int qty = Integer.parseInt(String.valueOf(body.get("stockQty")));
            if (qty < 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Stock cannot be negative.");
            item.setStockQty(qty);
        }
        return toItemDto(menuItemRepository.save(item), r);
    }

    @GetMapping("/search")
    public Map<String, Object> search(
            @RequestParam(required = false, defaultValue = "") String q,
            @RequestParam(required = false, defaultValue = "") String zone,
            @RequestParam(required = false, defaultValue = "") String diet,
            @RequestParam(required = false, defaultValue = "") String category,
            @RequestParam(required = false) Long maxBudgetPaise) {
        String cleanQ = q.trim().toLowerCase();
        // Curated bilingual synonyms
        String synonym = cleanQ.contains("golgappa") ? "pani puri"
                : cleanQ.contains("pani puri") ? "golgappa"
                : cleanQ;

        boolean vegOnly = "veg".equalsIgnoreCase(diet);
        String cleanZone = zone.trim().toLowerCase();
        String cleanCat = category.trim().toLowerCase();

        List<Restaurant> allKitchens = restaurantRepository.findByActiveTrue();
        Map<Long, Restaurant> kitchenMap = allKitchens.stream().collect(Collectors.toMap(Restaurant::getId, r -> r));
        List<MenuItem> allItems = menuItemRepository.findAll();

        List<Map<String, Object>> matchedDishes = new ArrayList<>();
        Set<Long> matchedKitchenIds = new LinkedHashSet<>();

        for (MenuItem item : allItems) {
            Restaurant r = kitchenMap.get(item.getRestaurantId());
            if (r == null) continue;
            if (!matchesZone(r, cleanZone)) continue;
            if (vegOnly && !item.isVeg()) continue;
            if (!cleanCat.isEmpty() && (item.getCategory() == null || !item.getCategory().toLowerCase().contains(cleanCat))) continue;
            if (maxBudgetPaise != null && (item.getPricePaise() + r.getDeliveryFeePaise() + r.getChargePaise()) > maxBudgetPaise) continue;

            boolean textMatch = cleanQ.isEmpty()
                    || contains(item.getName(), cleanQ) || contains(item.getDescription(), cleanQ)
                    || contains(item.getCategory(), cleanQ)
                    || contains(item.getName(), synonym) || contains(item.getDescription(), synonym);

            if (textMatch) {
                matchedDishes.add(toItemDto(item, r));
                matchedKitchenIds.add(r.getId());
            }
        }

        List<Map<String, Object>> matchedKitchens = new ArrayList<>();
        for (Restaurant r : allKitchens) {
            if (!matchesZone(r, cleanZone)) continue;
            boolean infoMatch = (cleanQ.isEmpty() && cleanCat.isEmpty() && !vegOnly)
                    || (!cleanQ.isEmpty() && (contains(r.getName(), cleanQ) || contains(r.getCuisines(), cleanQ)))
                    || matchedKitchenIds.contains(r.getId());
            if (infoMatch) {
                List<MenuItem> kItems = allItems.stream().filter(i -> i.getRestaurantId().equals(r.getId())).toList();
                if (vegOnly && kItems.stream().noneMatch(i -> i.isVeg() && i.isAvailable())) continue;
                matchedKitchens.add(toKitchenDto(r, kItems));
            }
        }

        return Map.of(
                "query", q,
                "kitchens", matchedKitchens,
                "dishes", matchedDishes,
                "appliedFilters", Map.of("zone", zone, "diet", diet, "category", category)
        );
    }

    @GetMapping("/products")
    public List<Product> products() {
        return productRepository.findAll();
    }

    @GetMapping("/recipes")
    public List<Recipe> recipes() {
        return recipeRepository.findAll();
    }

    @GetMapping("/recipes/{id}")
    public Recipe recipe(@PathVariable Long id) {
        return recipeRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Recipe not found."));
    }

    @GetMapping("/featured")
    public Map<String, Object> featured() {
        List<Restaurant> kitchens = restaurantRepository.findByActiveTrue();
        List<MenuItem> items = menuItemRepository.findAll().stream()
                .filter(MenuItem::isAvailable)
                .sorted(Comparator.comparingDouble(MenuItem::getRating).reversed())
                .limit(6)
                .toList();
        Map<Long, Restaurant> kMap = kitchens.stream().collect(Collectors.toMap(Restaurant::getId, r -> r));
        return Map.of(
                "featuredDishes", items.stream().map(i -> toItemDto(i, kMap.get(i.getRestaurantId()))).toList(),
                "kitchenCount", kitchens.size()
        );
    }

    private Restaurant resolveKitchen(String id) {
        return restaurantRepository.findByPublicId(id)
                .or(() -> {
                    try { return restaurantRepository.findById(Long.parseLong(id)); }
                    catch (NumberFormatException e) { return Optional.empty(); }
                })
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Kitchen not found."));
    }

    private MenuItem resolveMenuItem(String id) {
        return menuItemRepository.findByPublicId(id)
                .or(() -> {
                    try { return menuItemRepository.findById(Long.parseLong(id)); }
                    catch (NumberFormatException e) { return Optional.empty(); }
                })
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Menu item not found."));
    }

    private boolean matchesZone(Restaurant r, String cleanZone) {
        if (cleanZone.isEmpty() || cleanZone.equals("all")) return true;
        if (r.getLocation() != null && r.getLocation().toLowerCase().contains(cleanZone)) return true;
        if (r.getServiceZone() != null && r.getServiceZone().toLowerCase().contains(cleanZone)) return true;
        if (cleanZone.contains(",")) {
            for (String token : cleanZone.split(",")) {
                String t = token.trim();
                if (t.length() >= 3 && r.getLocation() != null && r.getLocation().toLowerCase().contains(t)) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean contains(String haystack, String needle) {
        return haystack != null && needle != null && !needle.isEmpty() && haystack.toLowerCase().contains(needle);
    }

    public static Map<String, Object> toKitchenDto(Restaurant r, List<MenuItem> items) {
        long vegCount = items.stream().filter(i -> i.isVeg() && i.isAvailable()).count();
        long availableCount = items.stream().filter(MenuItem::isAvailable).count();
        Map<String, Object> dto = new LinkedHashMap<>();
        dto.put("id", r.getId());
        dto.put("publicId", r.getPublicId());
        dto.put("name", r.getName());
        dto.put("cuisines", r.getCuisines());
        dto.put("rating", r.getRating());
        dto.put("deliveryTimeMinutes", r.getDeliveryTimeMinutes());
        dto.put("costForTwo", r.getCostForTwo());
        dto.put("imageName", r.getImageName());
        dto.put("location", r.getLocation());
        dto.put("serviceZone", r.getServiceZone());
        dto.put("latitude", r.getLatitude());
        dto.put("longitude", r.getLongitude());
        dto.put("active", r.isActive());
        dto.put("openHours", r.getOpenHours());
        dto.put("deliveryFeePaise", r.getDeliveryFeePaise());
        dto.put("chargePaise", r.getChargePaise());
        dto.put("hasVegItems", vegCount > 0);
        dto.put("availableItemCount", availableCount);
        return dto;
    }

    public static Map<String, Object> toItemDto(MenuItem i, Restaurant r) {
        Map<String, Object> dto = new LinkedHashMap<>();
        dto.put("id", i.getId());
        dto.put("publicId", i.getPublicId());
        dto.put("restaurantId", i.getRestaurantId());
        dto.put("kitchenPublicId", r != null ? r.getPublicId() : null);
        dto.put("kitchenName", r != null ? r.getName() : null);
        dto.put("kitchenLocation", r != null ? r.getLocation() : null);
        dto.put("name", i.getName());
        dto.put("description", i.getDescription());
        dto.put("price", i.getPrice());
        dto.put("pricePaise", i.getPricePaise() > 0 ? i.getPricePaise() : Math.round(i.getPrice() * 100));
        dto.put("category", i.getCategory());
        dto.put("isVeg", i.isVeg());
        dto.put("rating", i.getRating());
        dto.put("imageName", i.getImageName());
        dto.put("available", i.isAvailable());
        dto.put("stockQty", i.getStockQty());
        dto.put("servingInfo", i.getServingInfo());
        dto.put("spiceLevel", i.getSpiceLevel());
        dto.put("ingredientsVerified", i.getIngredientsVerified());
        dto.put("allergenStatus", i.getAllergenStatus());
        return dto;
    }
}
