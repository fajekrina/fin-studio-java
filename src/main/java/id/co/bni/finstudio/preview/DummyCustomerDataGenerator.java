package id.co.bni.finstudio.preview;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;
import org.springframework.stereotype.Component;

/**
 * Setara {@code generate_dummy_customer_data()} di {@code http_app/routes/preview.py}: key dan rentang nilai sama.
 * {@code randint(a, b)} Python inklusif di kedua ujung. Pilihan {@code None} menjadi {@code null}.
 * Menerima {@link RandomGenerator} agar test bisa memakai seed tetap.
 */
@Component
public class DummyCustomerDataGenerator {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    public Map<String, Object> generate() {
        return generate(RandomGenerator.getDefault());
    }

    public Map<String, Object> generate(RandomGenerator random) {
        R r = new R(random);
        Map<String, Object> d = new LinkedHashMap<>();
        // Customer Identity
        d.put("cif", "CIF" + r.randint(1000000, 9999999));
        d.put("as_of_date", LocalDate.now().minusDays(r.randint(0, 30)).format(DATE));
        d.put("nama", r.choice("Budi Santoso", "Siti Nurhaliza", "Ahmad Wijaya", "Dewi Lestari", "Rudi Hermawan"));
        d.put("jenis_kelamin", r.choice("M", "F"));
        d.put("agama", r.choice("Islam", "Kristen", "Katolik", "Hindu", "Budha", "Konghucu"));
        // Customer Segmentation
        d.put("segmen", r.choice("Mass Market", "Emerging Affluent", "Affluent", "HNI", "UHNW"));
        d.put("location", r.choice("Jakarta", "Surabaya", "Bandung", "Medan", "Semarang", "Yogyakarta"));
        d.put("tiering_aum", r.choice("<100M", "100M-500M", "500M-1B", "1B-5B", ">5B"));
        d.put("account_age_months", r.randint(12, 360));
        d.put("age", r.randint(25, 75));
        d.put("risk_profile", r.choice("Conservative", "Moderate", "Aggressive"));
        // Spending & Transaction 30 Days
        d.put("monthly_spend_30d", r.randint(1000000, 100000000));
        d.put("num_txn_30d", r.randint(5, 100));
        d.put("avg_txn_amt_30d", r.randint(100000, 10000000));
        category(d, r, "food_beverage", 30, 10000000, "Starbucks", "McDonald's", "KFC", "Indomie", "Grab Food", null);
        category(d, r, "lifestyle", 20, 15000000, "Uniqlo", "H&M", "Sephora", "Nike", "Zara", null);
        category(d, r, "travel_transport", 20, 20000000, "Garuda Indonesia", "Gojek", "Grab", "Lion Air",
                "Traveloka", null);
        category(d, r, "gadget_electronics", 15, 50000000, "Apple", "Samsung", "Xiaomi", "Tokopedia", "Shopee", null);
        category(d, r, "ecommerce", 50, 30000000, "Tokopedia", "Shopee", "Lazada", "Blibli", "JD.id", null);
        category(d, r, "health_beauty", 15, 5000000, "Watsons", "Guardian", "Kesehatan.com", "Klinik", null);
        category(d, r, "telco", 10, 500000, "Telkomsel", "Indosat", "XL Axiata", "Tri", null);
        category(d, r, "misc", 25, 10000000, "Bioskop", "Parkir", "Hotel", "Restoran", null);
        category(d, r, "groceries", 25, 8000000, "Carrefour", "Hypermart", "Giant", "Indomaret", "Alfamart", null);
        // Groceries Month 1..3
        for (int m = 1; m <= 3; m++) {
            d.put("count_groceries_txn_m" + m, r.randint(0, 25));
            d.put("total_groceries_spend_m" + m, r.randint(0, 8000000));
            d.put("top_groceries_merchant_m" + m, r.choice("Carrefour", "Hypermart", "Giant", "Indomaret", null));
        }
        // International Transactions 7 / 30 / 60 Days
        d.put("has_international_txn_7d", r.bool());
        d.put("count_international_txn_7d", r.randint(0, 5));
        d.put("total_international_spend_7d", r.randint(0, 50000000));
        d.put("top_international_merchant_7d", r.choice("Amazon", "Netflix", "Apple", "Disney", null));
        d.put("top_international_merchant_country_7d", r.choice("US", "SG", "UK", "JP", null));
        d.put("has_international_txn_30d", r.bool());
        d.put("count_international_txn_30d", r.randint(0, 10));
        d.put("total_international_spend_30d", r.randint(0, 100000000));
        d.put("top_international_merchant_30d", r.choice("Amazon", "Netflix", "Apple", "Google", "PayPal", null));
        d.put("top_international_merchant_country_30d", r.choice("US", "SG", "UK", "JP", "CN", null));
        d.put("has_international_txn_60d", r.bool());
        d.put("count_international_txn_60d", r.randint(0, 20));
        d.put("total_international_spend_60d", r.randint(0, 150000000));
        d.put("top_international_merchant_60d",
                r.choice("Amazon", "Netflix", "Apple", "Google", "PayPal", "Booking.com", null));
        d.put("top_international_merchant_country_60d", r.choice("US", "SG", "UK", "JP", "CN", "AU", null));
        // Product Balances
        d.put("product_balance_giro", r.randint(1000000, 500000000));
        d.put("product_balance_tabungan", r.randint(500000, 1000000000));
        d.put("product_balance_deposit", r.randint(0, 5000000000L));
        d.put("product_balance_dpk", r.randint(1000000, 5000000000L));
        // Multicurrency
        d.put("has_multicurrency", r.bool());
        d.put("balance_multicurrency", r.randint(0, 100000000));
        // Portfolios
        portfolio(d, r, "lifegoals", 10, 20);
        portfolio(d, r, "tapenas", 10, 15);
        portfolio(d, r, "deposito", 5, 10);
        portfolio(d, r, "rd_pasar_uang", 3, 8);
        portfolio(d, r, "rd_pendapatan_tetap", 3, 8);
        portfolio(d, r, "bonds", 5, 10);
        // Additional Life Goals Data
        d.put("portfolio_lifegoals_active_1", r.randint(0, 10));
        d.put("portfolio_lifegoals_all_time_1", r.randint(0, 20));
        d.put("portfolio_lifegoals_active_2", r.randint(0, 10));
        d.put("portfolio_lifegoals_all_time_2", r.randint(0, 20));
        return d;
    }

    /** has_txn_X_30d, count_X_txn_30d, total_X_spend_30d, top_X_merchant_30d. */
    private static void category(Map<String, Object> d, R r, String name, int maxCount, long maxTotal,
            String... merchants) {
        d.put("has_txn_" + name + "_30d", r.bool());
        d.put("count_" + name + "_txn_30d", r.randint(0, maxCount));
        d.put("total_" + name + "_spend_30d", r.randint(0, maxTotal));
        d.put("top_" + name + "_merchant_30d", r.choice(merchants));
    }

    /** has_X, portfolio_X_active, portfolio_X_all_time. */
    private static void portfolio(Map<String, Object> d, R r, String name, int maxActive, int maxAllTime) {
        d.put("has_" + name, r.bool());
        d.put("portfolio_" + name + "_active", r.randint(0, maxActive));
        d.put("portfolio_" + name + "_all_time", r.randint(0, maxAllTime));
    }

    private record R(RandomGenerator random) {

        long randint(long min, long max) {
            return random.nextLong(min, max + 1);
        }

        boolean bool() {
            return random.nextBoolean();
        }

        String choice(String... options) {
            List<String> list = Arrays.asList(options);
            return list.get(random.nextInt(list.size()));
        }
    }
}
