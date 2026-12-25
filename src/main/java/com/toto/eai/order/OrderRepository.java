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
                        l.address(), l.itemName(), l.price(), l.status());
            } catch (DuplicateKeyException e) {
                throw e; // 채번 충돌은 OrderService가 재시도한다
            } catch (DataAccessException e) {
                throw new OrderRowException(i, e);
            }
        }
    }

    /** 아직 운송회사로 보내지 않은 주문 */
    public List<PendingOrder> findPending() {
        return jdbc.query("SELECT ORDER_ID, USER_ID, ITEM_ID, ADDRESS FROM ORDER_TB "
                + "WHERE APPLICANT_KEY = ? AND STATUS = ? ORDER BY ORDER_ID",
                (rs, n) -> new PendingOrder(rs.getString(1), rs.getString(2), rs.getString(3),
                        rs.getString(4)), key, OrderStatus.SUCCESS);
    }

    /** 회계팀에 보낼 주문. 정보가 부족한 오류 주문은 빼고, 운송 전송만 실패한 주문은 포함한다 */
    public List<OrderRow> findExportable() {
        return jdbc.query("SELECT ORDER_ID, USER_ID, NAME, ADDRESS, ITEM_ID, ITEM_NAME, PRICE "
                + "FROM ORDER_TB WHERE APPLICANT_KEY = ? "
                + "AND (STATUS NOT LIKE ? OR STATUS LIKE ?) ORDER BY ORDER_ID",
                (rs, n) -> new OrderRow(rs.getString(1), rs.getString(2), rs.getString(3),
                        rs.getString(4), rs.getString(5), rs.getString(6), rs.getString(7)),
                key, OrderStatus.FAIL_PREFIX + "%", OrderStatus.SHIPMENT_FAIL_PREFIX + "%");
    }

    /** 전송 대기(SUCCESS) 상태일 때만 바꾼다. 바뀐 행이 없으면 false */
    public boolean changeStatus(String orderId, String status) {
        return jdbc.update("UPDATE ORDER_TB SET STATUS = ? "
                + "WHERE ORDER_ID = ? AND APPLICANT_KEY = ? AND STATUS = ?",
                status, orderId, key, OrderStatus.SUCCESS) == 1;
    }
}
