package com.toto.eai.export;

/** uncertain: 전송은 시작했지만 결과를 확인하지 못해 파일이 남아 있을 수 있음 */
public class FtpUploadException extends RuntimeException {
    private final boolean uncertain;

    public FtpUploadException(String message, boolean uncertain, Throwable cause) {
        super(message, cause);
        this.uncertain = uncertain;
    }

    public boolean uncertain() {
        return uncertain;
    }
}
