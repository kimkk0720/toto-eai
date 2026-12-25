package com.toto.eai.order;

import com.toto.eai.config.OrderDbConfig.ApplicantKey;
import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class OrderRepository {
    private final JdbcTemplate jdbc;
    private final String key;

    public OrderRepository(JdbcTemplate jdbc, ApplicantKey key) {
        this.jdbc = jdbc;
        this.key = key.value();
    }

    public String maxOrderId() {
        return jdbc.queryForObject("SELECT MAX(ORDER_ID) FROM ORDER_TB "
                + "WHERE APPLICANT_KEY = ? AND REGEXP_LIKE(ORDER_ID, '^[A-Z][0-9]{3}$')",
                String.class, key);
    }

    public void insert(List<String> ids, List<OrderLine> lines) {
        List<Object[]> rows = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            OrderLine l = lines.get(i);
            rows.add(new Object[] {ids.get(i), key, l.userId(), l.itemId(), l.name(),
                    l.address(), l.itemName(), l.price(), "N"});
        }
        jdbc.batchUpdate("INSERT INTO ORDER_TB (ORDER_ID, APPLICANT_KEY, USER_ID, ITEM_ID, "
                + "NAME, ADDRESS, ITEM_NAME, PRICE, STATUS) VALUES (?,?,?,?,?,?,?,?,?)", rows);
    }
}
