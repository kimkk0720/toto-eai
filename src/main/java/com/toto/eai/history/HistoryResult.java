package com.toto.eai.history;

/** START만 있고 결과가 없으면 그 단계 도중 중단된 것이다. UNKNOWN은 DB를 직접 확인해야 하는 상태 */
public enum HistoryResult { START, SUCCESS, FAIL, UNKNOWN }
