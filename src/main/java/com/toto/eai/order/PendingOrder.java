package com.toto.eai.order;

public record PendingOrder(String orderId, String userId, String itemId, String address) {
    public String sourceKey() {
        return userId + "/" + itemId;
    }
}
