package com.palais.catalog;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.palais.entity.*;
import com.palais.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

@Component
public class LocalSeedRunner implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(LocalSeedRunner.class);

    private final boolean enabled;
    private final RestaurantRepository restaurantRepository;
    private final MenuItemRepository menuItemRepository;
    private final ProductRepository productRepository;
    private final RecipeRepository recipeRepository;
    private final UserRepository userRepository;
    private final UserAddressRepository addressRepository;
    private final PasswordEncoder passwordEncoder;

    public LocalSeedRunner(
            @Value("${cloud-rasoi.local-seed.enabled:false}") boolean enabled,
            RestaurantRepository restaurantRepository,
            MenuItemRepository menuItemRepository,
            ProductRepository productRepository,
            RecipeRepository recipeRepository,
            UserRepository userRepository,
            UserAddressRepository addressRepository,
            PasswordEncoder passwordEncoder) {
        this.enabled = enabled;
        this.restaurantRepository = restaurantRepository;
        this.menuItemRepository = menuItemRepository;
        this.productRepository = productRepository;
        this.recipeRepository = recipeRepository;
        this.userRepository = userRepository;
        this.addressRepository = addressRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (!enabled) {
            log.info("Local seed runner disabled for this profile.");
            return;
        }
        seedProducts();
        seedRecipes();
        seedRestaurantsAndMenus();
        seedSyntheticUsers();
        log.info("Local seed check complete: {} kitchens, {} dishes, {} products, {} recipes, {} users",
                restaurantRepository.count(), menuItemRepository.count(),
                productRepository.count(), recipeRepository.count(), userRepository.count());
    }

    private void seedProducts() {
        if (productRepository.count() > 0) return;
        productRepository.saveAll(List.of(
            Product.builder().name("Signature Mango Chutney").subtitle("Sweet, tangy & artisanal")
                .description("Our signature sweet and tangy chutney made from fresh hand-picked Alphonso mangoes, slowly simmered with roasted cumin, ginger, and red chili flakes.")
                .category("Sauces").imageName("mango_chutney.jpg")
                .ingredients("Alphonso Mango;Cane Sugar;Ginger;Cumin;Red Chili;Salt")
                .nutritionEnergy("180 kcal").nutritionFat("0.2g").nutritionCarbs("44g").nutritionProtein("0.5g").nutritionSalt("1.2g").build(),
            Product.builder().name("Spicy Garlic Tadka Spread").subtitle("Rich, fiery & aromatic")
                .description("A creamy, velvety cashew-based spread infused with slow-roasted garlic cloves and a tempering (tadka) of Kashmiri red chilies and mustard seeds.")
                .category("Spreads").imageName("garlic_spread.jpg")
                .ingredients("Raw Cashews;Slow-Roasted Garlic;Kashmiri Red Chili;Mustard Seeds;Coconut Oil;Lemon Juice;Salt")
                .nutritionEnergy("310 kcal").nutritionFat("28g").nutritionCarbs("12g").nutritionProtein("7.5g").nutritionSalt("0.9g").build(),
            Product.builder().name("Coriander Mint Pesto").subtitle("Fresh, herbal & zesty")
                .description("A vibrant green herb pesto made from fresh organic coriander, mint leaves, green chilies, roasted peanuts, and lime juice.")
                .category("Sauces").imageName("mint_pesto.jpg")
                .ingredients("Fresh Coriander;Fresh Mint;Green Chilies;Roasted Peanuts;Lime Juice;Olive Oil;Salt")
                .nutritionEnergy("140 kcal").nutritionFat("12g").nutritionCarbs("6g").nutritionProtein("3.2g").nutritionSalt("1.1g").build(),
            Product.builder().name("Creamy Cashew Makhani Spread").subtitle("Velvety, mild & authentic")
                .description("Our signature dairy-free makhani spread, rich in cashew cream and infused with traditional Indian spices like fenugreek (kasuri methi) and cardamom.")
                .category("Spreads").imageName("makhani_spread.jpg")
                .ingredients("Cashew Cream;Tomato Paste;Kashmiri Chili;Kasuri Methi;Garlic;Cardamom;Salt")
                .nutritionEnergy("240 kcal").nutritionFat("21g").nutritionCarbs("9g").nutritionProtein("4.8g").nutritionSalt("0.8g").build()
        ));
    }

    private void seedRecipes() {
        if (recipeRepository.count() > 0) return;
        recipeRepository.saveAll(List.of(
            Recipe.builder().title("Falafel Wraps with Garlic Tadka")
                .description("Crispy chickpea falafel balls wrapped in warm, soft tortillas, loaded with fresh cucumber, tomatoes, onions, and smothered in our Spicy Garlic Tadka Spread.")
                .imageName("falafel_wrap.jpg").timeBadge("20 min").difficulty(2).badges("Easy,Vegan,Wrap")
                .ingredients("1 pack tortillas;6 falafel balls;1 cucumber sliced;1 tomato diced;3 tbsp Spicy Garlic Tadka Spread;Fresh coriander")
                .instructions("Warm the tortillas on a tandoor or pan;Spread a generous layer of Spicy Garlic Tadka Spread on each tortilla;Arrange the sliced cucumber, tomatoes, and warm falafel balls;Roll tightly and serve cut in half with extra chutney").build(),
            Recipe.builder().title("Makhani Paneer Flatbread")
                .description("A quick and incredibly delicious flatbread topped with marinated paneer cubes, capsicum, onions, and our Creamy Cashew Makhani Spread, baked to perfection.")
                .imageName("paneer_flatbread.jpg").timeBadge("15 min").difficulty(1).badges("Quick,Vegetarian,Baking")
                .ingredients("1 ready-made flatbread or naan;100g paneer cubes;1/2 capsicum sliced;1/2 red onion sliced;4 tbsp Creamy Cashew Makhani Spread;1 tsp chat masala")
                .instructions("Preheat your oven to 200C;Spread Creamy Cashew Makhani Spread evenly over the flatbread;Top with paneer cubes, sliced capsicum, and red onions;Bake for 8-10 minutes until crispy;Sprinkle chat masala and serve hot").build(),
            Recipe.builder().title("Artisanal Dosa Rollups")
                .description("Crispy South Indian masala dosa rollups filled with spiced potato mash, served with fresh Coriander Mint Pesto and coconut chutney.")
                .imageName("dosa_rollup.jpg").timeBadge("25 min").difficulty(3).badges("South Indian,Gluten-Free")
                .ingredients("1 cup dosa batter;1 cup spiced potato mash;3 tbsp Coriander Mint Pesto;Coconut chutney for serving")
                .instructions("Heat a non-stick tawa and spread the dosa batter thin;Drizzle oil and cook until golden and crispy;Spread Coriander Mint Pesto on the dosa;Place spiced potato mash in the center and roll tightly;Slice into rollups and serve").build()
        ));
    }

    private void seedRestaurantsAndMenus() {
        if (restaurantRepository.count() > 0) return;

        Restaurant r1 = saveKitchen("k_spicy_tadka", "Spicy Tadka", "North Indian, Punjabi, Mughlai", 4.3, 25, 400, "spicy_tadka.jpg", "Connaught Place, New Delhi", "New Delhi", 28.6315, 77.2167);
        Restaurant r2 = saveKitchen("k_dosa_express", "Dosa Express", "South Indian, Karnataka, Pure Veg", 4.5, 20, 250, "dosa_express.jpg", "Indiranagar, Bangalore", "Indiranagar, Bangalore", 12.9784, 77.6408);
        Restaurant r3 = saveKitchen("k_royal_biryani", "Royal Biryani House", "Biryani, Mughlai, Hyderabadi", 4.4, 30, 500, "royal_biryani.jpg", "Gachibowli, Hyderabad", "Hyderabad", 17.4401, 78.3489);
        Restaurant r4 = saveKitchen("k_chaat_corner", "Chaat Corner", "Street Food, Snacks, Fast Food", 4.2, 15, 150, "chaat_corner.jpg", "Juhu, Mumbai", "Mumbai", 19.0988, 72.8264);
        Restaurant r5 = saveKitchen("k_sweet_delight", "Sweet Delight", "Desserts, Bengali, Mithai", 4.6, 20, 300, "sweet_delight.jpg", "Salt Lake, Kolkata", "Kolkata", 22.5867, 88.4171);
        Restaurant r6 = saveKitchen("k_tandoori_heights", "Tandoori Heights", "North Indian, Kebabs, Mughlai", 4.4, 25, 450, "spicy_tadka.jpg", "Sector 29, Gurgaon", "Gurgaon", 28.4682, 77.0634);
        Restaurant r7 = saveKitchen("k_dakshin_delights", "Dakshin Delights", "South Indian, Kerala, Pure Veg", 4.3, 18, 200, "dosa_express.jpg", "Jayanagar, Bangalore", "Bangalore", 12.9250, 77.5938);
        Restaurant r8 = saveKitchen("k_biryani_nawab", "Biryani Nawab", "Biryani, Hyderabadi, Mughlai", 4.6, 22, 350, "royal_biryani.jpg", "Banjara Hills, Hyderabad", "Hyderabad", 17.4156, 78.4347);
        Restaurant r9 = saveKitchen("k_mumbai_masala", "Mumbai Masala", "Street Food, Fast Food, Snacks", 4.1, 15, 180, "chaat_corner.jpg", "Bandra West, Mumbai", "Mumbai", 19.0596, 72.8295);
        Restaurant r10 = saveKitchen("k_sweet_nirvana", "Sweet Nirvana", "Desserts, Bengali, Sweets", 4.7, 20, 280, "sweet_delight.jpg", "Park Street, Kolkata", "Kolkata", 22.5535, 88.3526);

        // 37 menu items matching baseline fixture (30 veg, 7 non-veg, 6 biryani)
        saveItem(r1, "mi_butter_paneer", "Butter Paneer Masala", "Rich and creamy cottage cheese cubes cooked in a tomato, butter, and cashew gravy.", 240, "Main Course", true, 4.5, "butter_paneer.jpg", "Serves 2", "Medium", "Paneer;Tomato;Butter;Cashews;Cream;Spices", "CONTAINS_DAIRY_NUTS");
        saveItem(r1, "mi_dal_makhani", "Dal Makhani", "Black lentils cooked overnight with butter and cream, slowly simmered on hot tandoor.", 210, "Main Course", true, 4.4, "dal_makhani.jpg", "Serves 2", "Mild", "Black Lentils;Butter;Cream;Tomato", "CONTAINS_DAIRY");
        saveItem(r1, "mi_butter_chicken", "Butter Chicken", "Tender tandoori chicken simmered in a smooth, velvety tomato, butter, and cream gravy.", 290, "Main Course", false, 4.7, "butter_chicken.jpg", "Serves 2", "Mild", "Chicken;Tomato;Butter;Cream;Spices", "CONTAINS_DAIRY");
        saveItem(r1, "mi_paneer_tikka", "Paneer Tikka", "Spiced cottage cheese cubes marinated in yogurt and grilled in a traditional clay oven.", 190, "Starters", true, 4.3, "paneer_tikka.jpg", "Serves 1-2", "Medium", "Paneer;Yogurt;Spices", "CONTAINS_DAIRY");
        saveItem(r1, "mi_chicken_tikka", "Chicken Tikka", "Boneless chicken chunks marinated in spices and yogurt, grilled to perfection in tandoor.", 220, "Starters", false, 4.5, "chicken_tikka.jpg", "Serves 1-2", "Medium", "Chicken;Yogurt;Spices", "CONTAINS_DAIRY");
        saveItem(r1, "mi_butter_naan", "Butter Naan", "Fine flour bread baked in tandoor and glazed with fresh butter.", 40, "Breads", true, 4.6, "butter_naan.jpg", "1 Pc", "None", "Refined Flour;Butter", "CONTAINS_GLUTEN_DAIRY");
        saveItem(r1, "mi_tandoori_roti", "Tandoori Roti", "Whole wheat flatbread baked in clay oven.", 25, "Breads", true, 4.2, "tandoori_roti.jpg", "1 Pc", "None", "Whole Wheat Flour", "CONTAINS_GLUTEN");

        saveItem(r2, "mi_masala_dosa", "Masala Dosa", "Crispy rice and lentil crepe stuffed with a spiced mashed potato filling, served with sambar and chutneys.", 90, "South Indian", true, 4.7, "masala_dosa.jpg", "Serves 1", "Mild", "Rice;Urad Dal;Potato;Mustard Seeds;Curry Leaves", "MAY_CONTAIN_TRACES");
        saveItem(r2, "mi_idli_sambar", "Idli Sambar (2 Pcs)", "Soft, fluffy steamed rice cakes served with hot vegetable lentil stew (sambar) and coconut chutney.", 60, "South Indian", true, 4.5, "idli_sambar.jpg", "Serves 1", "Mild", "Rice;Urad Dal;Toor Dal;Vegetables;Coconut", "UNKNOWN");
        saveItem(r2, "mi_medu_vada", "Medu Vada (2 Pcs)", "Crispy, deep-fried savory lentil doughnuts served with sambar and coconut chutney.", 70, "South Indian", true, 4.4, "medu_vada.jpg", "Serves 1", "Mild", "Urad Dal;Ginger;Green Chili;Curry Leaves", "UNKNOWN");
        saveItem(r2, "mi_rava_dosa", "Rava Onion Dosa", "Crispy crepe made of semolina and rice flour, topped with chopped onions and green chilies.", 110, "South Indian", true, 4.3, "rava_dosa.jpg", "Serves 1", "Medium", "Semolina;Rice Flour;Onion;Green Chili", "CONTAINS_GLUTEN");
        saveItem(r2, "mi_filter_coffee", "Filter Coffee", "Authentic South Indian chicory-blended coffee frothed with hot milk in a traditional brass tumbler.", 40, "Beverages", true, 4.8, "filter_coffee.jpg", "1 Cup", "None", "Coffee;Chicory;Milk;Sugar", "CONTAINS_DAIRY");

        saveItem(r3, "mi_chicken_biryani", "Chicken Dum Biryani", "Fragrant basmati rice layered with spiced marinated chicken, slow-cooked in dum style with saffron.", 290, "Biryani", false, 4.8, "chicken_biryani.jpg", "Serves 1-2", "Medium", "Basmati Rice;Chicken;Saffron;Yogurt;Spices", "CONTAINS_DAIRY");
        saveItem(r3, "mi_mutton_biryani", "Mutton Biryani", "Traditional Hyderabadi biryani cooked with tender pieces of spiced mutton and aromatic basmati rice.", 350, "Biryani", false, 4.7, "mutton_biryani.jpg", "Serves 1-2", "Spicy", "Basmati Rice;Mutton;Saffron;Spices", "UNKNOWN");
        saveItem(r3, "mi_paneer_biryani", "Paneer Dum Biryani", "Aromatic basmati rice cooked on dum with marinated cottage cheese cubes and rich Indian spices.", 260, "Biryani", true, 4.6, "paneer_biryani.jpg", "Serves 1-2", "Medium", "Basmati Rice;Paneer;Yogurt;Spices", "CONTAINS_DAIRY");
        saveItem(r3, "mi_veg_biryani", "Veg Hyderabadi Biryani", "Long grain basmati rice cooked with fresh seasonal vegetables and spices in Hyderabadi style.", 240, "Biryani", true, 4.5, "veg_biryani.jpg", "Serves 1-2", "Medium", "Basmati Rice;Mixed Vegetables;Spices", "UNKNOWN");
        saveItem(r3, "mi_garlic_naan", "Garlic Naan", "Tandoori naan topped with minced garlic, fresh coriander, and butter.", 50, "Breads", true, 4.4, "garlic_naan.jpg", "1 Pc", "Mild", "Refined Flour;Garlic;Butter", "CONTAINS_GLUTEN_DAIRY");
        saveItem(r3, "mi_mirchi_salan", "Mirchi Ka Salan", "A traditional spicy Hyderabadi side dish made of green chilies, peanuts, sesame, and tamarind.", 80, "Sides", true, 4.1, "mirchi_salan.jpg", "Serves 2", "Spicy", "Green Chilies;Peanuts;Sesame;Tamarind", "CONTAINS_PEANUTS_SESAME");

        saveItem(r4, "mi_pani_puri", "Pani Puri (Golgappa)", "Crispy hollow puris filled with spicy tamarind water, potatoes, chickpeas, and sweet chutney.", 50, "Chaat", true, 4.8, "pani_puri.jpg", "6 Pcs", "Spicy", "Semolina;Tamarind;Mint;Potato;Chickpeas", "CONTAINS_GLUTEN");
        saveItem(r4, "mi_samosa_chaat", "Samosa Chaat", "Crushed spiced potato pastries topped with hot chickpea curry, yogurt, sweet & sour chutneys, and sev.", 70, "Chaat", true, 4.4, "samosa_chaat.jpg", "Serves 1", "Medium", "Flour;Potato;Chickpeas;Yogurt;Sev", "CONTAINS_GLUTEN_DAIRY");
        saveItem(r4, "mi_chole_bhature", "Chole Bhature", "A combination of spicy chickpea curry (chole) and deep-fried leavened sourdough bread (bhatura).", 120, "Snacks", true, 4.6, "chole_bhature.jpg", "Serves 1", "Medium", "Chickpeas;Refined Flour;Spices", "CONTAINS_GLUTEN");
        saveItem(r4, "mi_pav_bhaji", "Pav Bhaji", "A spicy blend of mashed vegetables cooked in butter, served with soft toasted buttered bread buns.", 100, "Snacks", true, 4.5, "pav_bhaji.jpg", "Serves 1", "Medium", "Mixed Vegetables;Butter;Bread Buns", "CONTAINS_GLUTEN_DAIRY");

        saveItem(r5, "mi_gulab_jamun", "Gulab Jamun (2 Pcs)", "Deep-fried milk-solid dumplings soaked in warm cardamom-flavored sugar syrup.", 60, "Sweets", true, 4.7, "gulab_jamun.jpg", "2 Pcs", "None", "Milk Solids;Sugar;Cardamom", "CONTAINS_DAIRY");
        saveItem(r5, "mi_rasgulla", "Rasgulla (2 Pcs)", "Spongy and soft cottage cheese balls cooked in light sugar syrup.", 50, "Sweets", true, 4.5, "rasgulla.jpg", "2 Pcs", "None", "Chenna;Sugar", "CONTAINS_DAIRY");
        saveItem(r5, "mi_kulfi", "Kesar Pista Kulfi", "Traditional Indian rich, dense ice cream flavored with saffron, pistachios, and green cardamom.", 80, "Sweets", true, 4.7, "kulfi.jpg", "1 Pc", "None", "Milk;Saffron;Pistachio;Cardamom", "CONTAINS_DAIRY_NUTS");
        saveItem(r5, "mi_sweet_lassi", "Sweet Lassi", "Chilled sweet yogurt beverage topped with a dollop of fresh malai and nuts.", 70, "Beverages", true, 4.6, "lassi.jpg", "1 Glass", "None", "Yogurt;Sugar;Nuts", "CONTAINS_DAIRY_NUTS");

        saveItem(r6, "mi_kadhai_paneer", "Kadhai Paneer", "Paneer cubes cooked with bell peppers and freshly ground spices in a traditional kadhai.", 230, "Main Course", true, 4.4, "butter_paneer.jpg", "Serves 2", "Medium", "Paneer;Bell Pepper;Spices", "CONTAINS_DAIRY");
        saveItem(r6, "mi_murg_malai", "Murg Malai Tikka", "Chicken chunks marinated in cream, cheese, and mild spices, grilled in clay oven.", 240, "Starters", false, 4.5, "chicken_tikka.jpg", "Serves 1-2", "Mild", "Chicken;Cream;Cheese", "CONTAINS_DAIRY");
        saveItem(r6, "mi_lacha_paratha", "Lacha Paratha", "Layered whole wheat bread baked in tandoor.", 35, "Breads", true, 4.3, "tandoori_roti.jpg", "1 Pc", "None", "Whole Wheat Flour;Ghee", "CONTAINS_GLUTEN_DAIRY");

        saveItem(r7, "mi_onion_rava_dosa", "Onion Rava Masala Dosa", "Crispy semolina crepe topped with onions and filled with potato masala.", 105, "South Indian", true, 4.4, "rava_dosa.jpg", "Serves 1", "Medium", "Semolina;Onion;Potato", "CONTAINS_GLUTEN");
        saveItem(r7, "mi_coconut_lassi", "Coconut Lassi", "Frothed yogurt drink with fresh coconut milk and cardamom.", 65, "Beverages", true, 4.5, "lassi.jpg", "1 Glass", "None", "Yogurt;Coconut Milk;Cardamom", "CONTAINS_DAIRY");

        saveItem(r8, "mi_special_mutton_biryani", "Special Mutton Dum Biryani", "Slow dum-cooked premium basmati rice with tender lamb chops and authentic Hyderabadi spices.", 360, "Biryani", false, 4.8, "mutton_biryani.jpg", "Serves 1-2", "Spicy", "Basmati Rice;Mutton;Spices", "UNKNOWN");
        saveItem(r8, "mi_egg_biryani", "Egg Biryani", "Fragrant rice cooked with boiled eggs and caramelized onions.", 210, "Biryani", false, 4.3, "chicken_biryani.jpg", "Serves 1", "Medium", "Basmati Rice;Eggs;Onion;Spices", "CONTAINS_EGG");

        saveItem(r9, "mi_dahi_puri", "Dahi Puri", "Crispy puris stuffed with potatoes, sweet yogurt, tamarind chutney, and fine sev.", 60, "Chaat", true, 4.5, "pani_puri.jpg", "6 Pcs", "Mild", "Semolina;Potato;Yogurt;Tamarind", "CONTAINS_GLUTEN_DAIRY");
        saveItem(r9, "mi_vada_pav", "Vada Pav (2 Pcs)", "The iconic Mumbai spicy potato fritter stuffed inside a soft bread bun with dry garlic chutney.", 50, "Snacks", true, 4.7, "pav_bhaji.jpg", "2 Pcs", "Spicy", "Potato;Bread Bun;Garlic Chutney", "CONTAINS_GLUTEN");

        saveItem(r10, "mi_mishti_doi", "Mishti Doi", "Traditional Bengali sweetened yogurt fermented in a clay pot.", 70, "Sweets", true, 4.9, "gulab_jamun.jpg", "1 Cup", "None", "Milk;Jaggery;Yogurt Culture", "CONTAINS_DAIRY");
        saveItem(r10, "mi_sandesh", "Sandesh (4 Pcs)", "Bengali dessert made of fresh cottage cheese, cardamom, and saffron.", 90, "Sweets", true, 4.6, "rasgulla.jpg", "4 Pcs", "None", "Chenna;Sugar;Saffron", "CONTAINS_DAIRY");
    }

    private Restaurant saveKitchen(String publicId, String name, String cuisines, double rating, int eta, int costForTwo, String img, String location, String zone, double lat, double lng) {
        return restaurantRepository.save(Restaurant.builder()
                .publicId(publicId).name(name).cuisines(cuisines).rating(rating)
                .deliveryTimeMinutes(eta).costForTwo(costForTwo).imageName(img)
                .location(location).serviceZone(zone).latitude(lat).longitude(lng)
                .active(true).openHours("09:00-22:30 IST").deliveryFeePaise(4000L).chargePaise(2000L).build());
    }

    private void saveItem(Restaurant r, String publicId, String name, String desc, double price, String cat, boolean veg, double rating, String img, String serving, String spice, String ingredients, String allergenStatus) {
        menuItemRepository.save(MenuItem.builder()
                .publicId(publicId).restaurantId(r.getId()).name(name).description(desc)
                .price(price).pricePaise(Math.round(price * 100)).category(cat).isVeg(veg)
                .rating(rating).imageName(img).available(true).stockQty(50)
                .servingInfo(serving).spiceLevel(spice).ingredientsVerified(ingredients).allergenStatus(allergenStatus).build());
    }

    private void seedSyntheticUsers() {
        if (userRepository.count() > 0) return;

        // Deterministic local-only synthetic dev passwords (never used in prod!)
        List<Map<String, String>> accounts = new ArrayList<>();
        User customerA = createUser("customer", "LocalDemo#2026", "customer.a@local.test", "9800000001", "Flat 405, Block B, Indiranagar, Bangalore", "CUSTOMER", null, "Indiranagar, Bangalore", accounts);
        createUser("customer_b", "LocalDemoB#2026", "customer.b@local.test", "9800000002", "12th Main, Indiranagar, Bangalore", "CUSTOMER", null, "Indiranagar, Bangalore", accounts);
        createUser("kitchen_dosa", "KitchenDemo#2026", "kitchen.dosa@local.test", "9800000003", "Dosa Express Kitchen, Indiranagar", "KITCHEN_MANAGER", "k_dosa_express", "Indiranagar, Bangalore", accounts);
        createUser("dispatcher", "DispatchDemo#2026", "dispatch@local.test", "9800000004", "Central Dispatch, Bangalore", "DISPATCHER", null, "Bangalore", accounts);
        createUser("rider_1", "RiderDemo#2026", "rider1@local.test", "9800000005", "Indiranagar Hub", "RIDER", null, "Indiranagar, Bangalore", accounts);
        createUser("admin", "AdminDemo#2026", "admin@local.test", "9800000006", "Cloud Rasoi HQ", "ADMIN", null, "ALL", accounts);

        addressRepository.saveAll(List.of(
            UserAddress.builder().userId(customerA.getId()).label("Home").addressLine("Flat 405, Block B, Indiranagar, Bangalore").latitude(12.9716).longitude(77.6412).build(),
            UserAddress.builder().userId(customerA.getId()).label("Work").addressLine("Tech Park Phase 2, Whitefield, Bangalore").latitude(12.9698).longitude(77.7499).build(),
            UserAddress.builder().userId(customerA.getId()).label("Other").addressLine("Grand Plaza, Connaught Place, New Delhi").latitude(28.6304).longitude(77.2177).build()
        ));

        try {
            Path localDir = Path.of("../.local");
            if (!Files.exists(localDir)) {
                localDir = Path.of(".local");
            }
            Files.createDirectories(localDir);
            new ObjectMapper().writerWithDefaultPrettyPrinter()
                    .writeValue(localDir.resolve("demo-accounts.json").toFile(), accounts);
        } catch (Exception e) {
            log.warn("Could not write .local/demo-accounts.json: {}", e.getMessage());
        }
    }

    private User createUser(String username, String rawPass, String email, String phone, String address, String role, String kitchenId, String zone, List<Map<String, String>> out) {
        User u = userRepository.save(User.builder()
                .publicId("u_" + username)
                .username(username)
                .password(passwordEncoder.encode(rawPass))
                .email(email).phone(phone).address(address)
                .role(role).assignedKitchenId(kitchenId).assignedZone(zone)
                .resetRequired(false).build());
        Map<String, String> entry = new LinkedHashMap<>();
        entry.put("username", username);
        entry.put("password", rawPass);
        entry.put("role", role);
        if (kitchenId != null) entry.put("assignedKitchenId", kitchenId);
        out.add(entry);
        return u;
    }
}
