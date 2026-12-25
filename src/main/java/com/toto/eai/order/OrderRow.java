package com.toto.eai.order;

public record OrderRow(String orderId, String userId, String name, String address,
                       String itemId, String itemName, String price) {
    public String sourceKey() {
        return userId + "/" + itemId;
    }
}
