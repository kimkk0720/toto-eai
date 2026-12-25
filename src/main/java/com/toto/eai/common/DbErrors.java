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
}
