package com.toto.eai.history;

/**
 * 처리 순서대로 나열한다. IF-02 단계는 구현할 때 추가한다.
 * IF-01: RECEIVE, PARSE, VALIDATE, SAVE / IF-03: SHIP(운송 DB 저장), STATUS_UPDATE(주문 상태 변경)
 */
public enum Stage { RECEIVE, PARSE, VALIDATE, SAVE, SHIP, STATUS_UPDATE }
