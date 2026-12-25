package com.toto.eai.common;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;

/** 과제 규격: SHA-1(전화번호) 앞 16바이트를 키로 쓰는 AES-128/ECB/PKCS5Padding */
public final class AesDecryptor {
    private final SecretKeySpec key;

    public AesDecryptor(String phoneNumber) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-1")
                    .digest(phoneNumber.getBytes(StandardCharsets.UTF_8));
            this.key = new SecretKeySpec(Arrays.copyOf(hash, 16), "AES");
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    public String decrypt(String base64) {
        try {
            Cipher cipher = Cipher.getInstance("AES/ECB/PKCS5Padding");
            cipher.init(Cipher.DECRYPT_MODE, key);
            byte[] plain = cipher.doFinal(Base64.getMimeDecoder().decode(base64));
            return new String(plain, StandardCharsets.UTF_8);
        } catch (GeneralSecurityException e) {
            throw new IllegalArgumentException("복호화 실패: 전화번호 형식을 확인하세요", e);
        }
    }
}
