package com.toto.eai.shipment;

import com.toto.eai.config.ApplicantKey;
import java.util.Optional;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ShipmentRepository {
    private final JdbcTemplate jdbc;
    private final String key;

    public ShipmentRepository(@Qualifier("shipmentDataSource") DataSource ds, ApplicantKey key) {
        this.jdbc = new JdbcTemplate(ds);
        this.key = key.value();
    }

    public Optional<Shipment> find(String shipmentId) {
        return jdbc.query("SELECT SHIPMENT_ID, ORDER_ID, ITEM_ID, ADDRESS FROM SHIPMENT_TB "
                + "WHERE SHIPMENT_ID = ? AND APPLICANT_KEY = ?",
                (rs, n) -> new Shipment(rs.getString(1), rs.getString(2), rs.getString(3),
                        rs.getString(4)), shipmentId, key).stream().findFirst();
    }

    public void insert(Shipment s) {
        jdbc.update("INSERT INTO SHIPMENT_TB (SHIPMENT_ID, APPLICANT_KEY, ORDER_ID, ITEM_ID, ADDRESS) "
                + "VALUES (?,?,?,?,?)", s.shipmentId(), key, s.orderId(), s.itemId(), s.address());
    }
}
