package com.toto.eai.export;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.ftpserver.ConnectionConfigFactory;
import org.apache.ftpserver.FtpServer;
import org.apache.ftpserver.FtpServerFactory;
import org.apache.ftpserver.ftplet.*;
import org.apache.ftpserver.listener.Listener;
import org.apache.ftpserver.listener.ListenerFactory;
import org.apache.ftpserver.usermanager.impl.BaseUser;
import org.apache.ftpserver.usermanager.impl.WritePermission;

/** 과제 FTP와 같은 제한(다운로드·덮어쓰기·이름 변경·삭제 불가)을 둔 로컬 서버. 계정 test/test */
public class LocalFtpServer {
    private final FtpServer server;
    private final Listener listener;
    final Path root;
    volatile boolean rejectUpload;
    volatile boolean truncateUpload;

    LocalFtpServer(int port, Path root) throws IOException, FtpException {
        this.root = Files.createDirectories(root);
        FtpServerFactory factory = new FtpServerFactory();
        ListenerFactory lf = new ListenerFactory();
        lf.setServerAddress("127.0.0.1");
        lf.setPort(port);
        listener = lf.createListener();
        factory.addListener("default", listener);
        factory.setConnectionConfig(new ConnectionConfigFactory().createConnectionConfig());
        BaseUser user = new BaseUser();
        user.setName("test");
        user.setPassword("test");
        user.setHomeDirectory(root.toAbsolutePath().toString());
        user.setAuthorities(List.of(new WritePermission()));
        factory.getUserManager().save(user);
        factory.setFtplets(new HashMap<>(Map.of("rules", new Rules()))); // 종료할 때 비운다
        server = factory.createServer();
        server.start();
    }

    int port() {
        return listener.getPort();
    }

    void stop() {
        server.stop();
    }

    private class Rules extends DefaultFtplet {
        @Override
        public FtpletResult onUploadStart(FtpSession s, FtpRequest r) throws FtpException {
            return rejectUpload || Files.exists(root.resolve(r.getArgument())) ? deny(s) : FtpletResult.DEFAULT;
        }

        @Override
        public FtpletResult onUploadEnd(FtpSession s, FtpRequest r) throws IOException {
            if (truncateUpload) {
                Files.write(root.resolve(r.getArgument()), new byte[3]);
            }
            return FtpletResult.DEFAULT;
        }

        @Override
        public FtpletResult onDownloadStart(FtpSession s, FtpRequest r) throws FtpException {
            return deny(s);
        }

        @Override
        public FtpletResult onDeleteStart(FtpSession s, FtpRequest r) throws FtpException {
            return deny(s);
        }

        @Override
        public FtpletResult onRenameStart(FtpSession s, FtpRequest r) throws FtpException {
            return deny(s);
        }

        private FtpletResult deny(FtpSession s) throws FtpException {
            s.write(new DefaultFtpReply(550, "Permission denied"));
            return FtpletResult.SKIP;
        }
    }

    public static void main(String[] args) throws Exception {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : 2121;
        Path root = Path.of(args.length > 1 ? args[1] : "data/local/ftp");
        new LocalFtpServer(port, root);
        System.out.println("로컬 FTP 실행 중: localhost:" + port + ", 저장 위치 " + root.toAbsolutePath()
                + " (종료: Ctrl+C)");
    }
}
