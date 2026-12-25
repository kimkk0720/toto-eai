package com.toto.eai.export;

public record FtpSettings(String host, int port, String user, String password, String path) {
    @Override
    public String toString() {
        return "FtpSettings[접속정보 숨김]";
    }
}
