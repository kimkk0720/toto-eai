package com.toto.eai.export;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.Duration;
import org.apache.commons.net.ftp.FTP;
import org.apache.commons.net.ftp.FTPClient;
import org.apache.commons.net.ftp.FTPFile;
import org.apache.commons.net.ftp.FTPReply;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** 목록 조회와 신규 업로드만 허용된 FTP. 삭제·이름 변경이 안 되므로 임시 파일명을 쓰지 않는다 */
@Component
public class FtpUploader {
    private static final Logger log = LoggerFactory.getLogger(FtpUploader.class);
    private static final long NOT_FOUND = -1;
    private final FtpSettings settings;

    public FtpUploader(FtpSettings settings) {
        this.settings = settings;
    }

    /** 올린 뒤 목록에서 크기를 비교해 온전히 올라갔는지 확인한다 */
    public void upload(String fileName, byte[] content) {
        FTPClient ftp = connect();
        try {
            if (remoteSize(ftp, fileName) != NOT_FOUND) {
                throw new FtpUploadException("같은 이름의 파일이 이미 있습니다", false, null);
            }
        } catch (IOException e) {
            close(ftp);
            throw new FtpUploadException("FTP 목록 조회 실패", false, e);
        } catch (FtpUploadException e) {
            close(ftp);
            throw e;
        }

        long size;
        try {
            if (!ftp.storeFile(fileName, new ByteArrayInputStream(content))) {
                throw rejected("FTP 업로드 거부", ftp);
            }
            size = remoteSize(ftp, fileName);
        } catch (IOException e) {
            // 전송 도중 끊겼다면 새 접속으로 실제 결과를 확인한다
            log.warn("FTP 전송 중 오류, 결과를 다시 확인합니다: {}", fileName, e);
            size = sizeByNewConnection(fileName, e);
        } finally {
            close(ftp);
        }
        if (size != content.length) {
            throw new FtpUploadException(size == NOT_FOUND ? "업로드한 파일이 목록에 없습니다"
                    : "파일 크기 불일치 (보낸 크기 " + content.length + ", FTP " + size
                            + "). 불완전한 파일이 FTP에 남아 있습니다", false, null);
        }
    }

    private long sizeByNewConnection(String fileName, IOException original) {
        FTPClient ftp = null;
        try {
            ftp = connect();
            return remoteSize(ftp, fileName);
        } catch (IOException | FtpUploadException e) {
            original.addSuppressed(e);
            throw new FtpUploadException("전송 중 접속이 끊겨 결과를 확인하지 못했습니다", true, original);
        } finally {
            if (ftp != null) {
                close(ftp);
            }
        }
    }

    private FTPClient connect() {
        FTPClient ftp = new FTPClient();
        ftp.setControlEncoding("UTF-8"); // 한글 파일명
        ftp.setConnectTimeout(10_000);
        ftp.setDefaultTimeout(10_000);
        ftp.setDataTimeout(Duration.ofSeconds(30));
        try {
            ftp.connect(settings.host(), settings.port());
            if (!FTPReply.isPositiveCompletion(ftp.getReplyCode())) {
                throw rejected("FTP 접속 거부", ftp);
            }
            if (!ftp.login(settings.user(), settings.password())) {
                throw rejected("FTP 로그인 실패", ftp);
            }
            ftp.enterLocalPassiveMode();
            if (!settings.path().isBlank() && !ftp.changeWorkingDirectory(settings.path())) {
                throw rejected("FTP 경로 이동 실패", ftp);
            }
            if (!ftp.setFileType(FTP.BINARY_FILE_TYPE)) {
                throw rejected("FTP 전송 모드 설정 실패", ftp);
            }
            return ftp;
        } catch (IOException e) {
            close(ftp);
            throw new FtpUploadException("FTP 접속 실패 (서버 로그 확인)", false, e);
        } catch (FtpUploadException e) {
            close(ftp);
            throw e;
        }
    }

    private static long remoteSize(FTPClient ftp, String fileName) throws IOException {
        FTPFile[] files = ftp.listFiles();
        if (!FTPReply.isPositiveCompletion(ftp.getReplyCode())) {
            throw new IOException("LIST 응답 코드 " + ftp.getReplyCode());
        }
        for (FTPFile f : files) {
            if (f != null && fileName.equals(f.getName())) {
                return f.getSize();
            }
        }
        return NOT_FOUND;
    }

    private static FtpUploadException rejected(String message, FTPClient ftp) {
        log.warn("{}: {}", message, String.valueOf(ftp.getReplyString()).strip());
        return new FtpUploadException(message + " (응답 코드 " + ftp.getReplyCode() + ")", false, null);
    }

    private static void close(FTPClient ftp) {
        try {
            if (ftp.isConnected()) {
                ftp.disconnect();
            }
        } catch (IOException e) {
            log.debug("FTP 접속 종료 실패", e);
        }
    }
}
