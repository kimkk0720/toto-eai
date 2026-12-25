package com.toto.eai.order;

import com.toto.eai.config.ApplicantKey;
import java.util.List;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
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

    /** 오류가 난 주문을 특정하려고 batch 대신 한 건씩 넣는다. 트랜잭션은 호출자가 묶는다 */
    public void insert(List<String> ids, List<OrderLine> lines) {
        for (int i = 0; i < lines.size(); i++) {
            OrderLine l = lines.get(i);
            try {
                jdbc.update("INSERT INTO ORDER_TB (ORDER_ID, APPLICANT_KEY, USER_ID, ITEM_ID, "
                        + "NAME, ADDRESS, ITEM_NAME, PRICE, STATUS) VALUES (?,?,?,?,?,?,?,?,?)",
                        ids.get(i), key, l.userId(), l.itemId(), l.name(),
                        l.address(), l.itemName(), l.price(), "N");
            } catch (DuplicateKeyException e) {
                throw e; // 채번 충돌은 OrderService가 재시도한다
            } catch (DataAccessException e) {
                throw new OrderRowException(i, e);
            }
        }
    }
}
