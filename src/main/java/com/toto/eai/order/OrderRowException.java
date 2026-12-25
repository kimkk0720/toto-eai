package com.toto.eai.order;

/** 여러 건을 저장하다가 몇 번째 주문에서 멈췄는지 전달한다 */
public class OrderRowException extends RuntimeException {
    private final int index;

    public OrderRowException(int index, Throwable cause) {
        super(cause);
        this.index = index;
    }

    public int index() {
        return index;
    }
}
