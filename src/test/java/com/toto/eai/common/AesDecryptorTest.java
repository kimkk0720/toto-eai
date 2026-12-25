package com.toto.eai.common;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class AesDecryptorTest {
    // openssl 등 외부 도구로 만든 고정값
    @Test
    void decryptsKnownCipherText() {
        assertEquals("hello 토토", new AesDecryptor("010-1234-5678").decrypt("0qZ/OkNbLA8K1GM2nj9fOw=="));
    }
}
