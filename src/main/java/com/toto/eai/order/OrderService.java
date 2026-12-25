package com.toto.eai.order;

import java.util.List;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class OrderService {
    private final OrderRepository repository;
    private final TransactionTemplate tx;

    public OrderService(OrderRepository repository, TransactionTemplate tx) {
        this.repository = repository;
        this.tx = tx;
    }

    /** synchronized: 커밋까지 끝난 뒤 다음 요청이 채번하도록 한다 */
    public synchronized List<String> save(List<OrderLine> lines) {
        for (int attempt = 1; ; attempt++) {
            try {
                return tx.execute(status -> {
                    List<String> ids = OrderIdGenerator.next(repository.maxOrderId(), lines.size());
                    repository.insert(ids, lines);
                    return ids;
                });
            } catch (DuplicateKeyException e) {
                if (attempt == 3) {
                    throw e;
                }
            }
        }
    }
}
