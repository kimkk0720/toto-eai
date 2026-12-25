package com.toto.eai.order;

/**
 * ORDER_TB.STATUS 값. 쇼핑몰 담당자가 자기 테이블만 보고도 상태와 사유를 알 수 있게 한다.
 * SUCCESS(정상 접수, 운송 전송 대상) → SHIPPED(운송 전송 완료) / FAIL: 사유
 */
public final class OrderStatus {
    public static final String SUCCESS = "SUCCESS";
    public static final String SHIPPED = "SHIPPED";
    public static final String FAIL_PREFIX = "FAIL: ";
    /** 주문 자체는 정상이지만 운송 전송에 실패한 경우의 접두어 */
    public static final String SHIPMENT_FAIL_PREFIX = FAIL_PREFIX + "SHIPMENT ";
    private static final int MAX_LENGTH = 100;

    private OrderStatus() {}

    /** reason은 영문이어야 한다. 컬럼 길이(100)를 넘으면 자르고 전체 내용은 이력에 남긴다 */
    public static String fail(String reason) {
        String s = FAIL_PREFIX + reason;
        return s.length() <= MAX_LENGTH ? s : s.substring(0, MAX_LENGTH);
    }
}
