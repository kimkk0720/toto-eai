package com.toto.eai.order;

public record OrderLine(String userId, String itemId, String name,
                        String address, String itemName, String price) {
    public String sourceKey() {
        return userId + "/" + itemId;
    }
}
