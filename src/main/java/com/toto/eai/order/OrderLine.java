package com.toto.eai.order;

/** ORDER_TB 한 행. failReason이 있으면 정보가 부족한 오류 주문이며, 없는 값은 null이다 */
public record OrderLine(String userId, String itemId, String name, String address,
                        String itemName, String price, String failReason) {
    public boolean valid() {
        return failReason == null;
    }

    public String status() {
        return valid() ? OrderStatus.SUCCESS : OrderStatus.fail(failReason);
    }

    public String sourceKey() {
        return (userId == null ? "?" : userId) + "/" + (itemId == null ? "?" : itemId);
    }
}
