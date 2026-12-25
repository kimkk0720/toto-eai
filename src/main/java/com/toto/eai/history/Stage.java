package com.toto.eai.history;

/**
 * IF-01: RECEIVE, PARSE, VALIDATE, SAVE
 * IF-02: EXPORT_FILE(목록 파일 생성), UPLOAD(FTP 업로드)
 * IF-03: SHIP(운송 DB 저장), STATUS_UPDATE(주문 상태 변경)
 */
public enum Stage { RECEIVE, PARSE, VALIDATE, SAVE, EXPORT_FILE, UPLOAD, SHIP, STATUS_UPDATE }
