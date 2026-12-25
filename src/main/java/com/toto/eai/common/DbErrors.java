package com.toto.eai.common;

import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.RecoverableDataAccessException;
import org.springframework.dao.TransientDataAccessResourceException;

public final class DbErrors {
    private DbErrors() {}

    /** 특정 주문의 문제가 아니라 DB 접속 자체의 문제인지 */
    public static boolean isConnectionProblem(Throwable e) {
        return e instanceof DataAccessResourceFailureException
                || e instanceof TransientDataAccessResourceException
                || e instanceof RecoverableDataAccessException;
    }

    /** 가장 안쪽 원인의 첫 줄. 예: ORA-12899: ... */
    public static String rootMessage(Throwable e) {
        while (e.getCause() != null) {
            e = e.getCause();
        }
        return String.valueOf(e.getMessage()).lines().findFirst().orElse(e.getClass().getSimpleName());
    }

    /** 접속 오류 원문에는 서버 주소가 들어갈 수 있어 이력에는 남기지 않는다 */
    public static String describe(RuntimeException e) {
        return isConnectionProblem(e) ? "DB 접속 실패 (서버 로그 확인)" : rootMessage(e);
    }
}
