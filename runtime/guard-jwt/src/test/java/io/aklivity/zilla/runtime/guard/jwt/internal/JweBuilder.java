/*
 * Copyright 2021-2026 Aklivity Inc
 *
 * Licensed under the Aklivity Community License (the "License"); you may not use
 * this file except in compliance with the License.  You may obtain a copy of the
 * License at
 *
 *   https://www.aklivity.io/aklivity-community-license/
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS, WITHOUT
 * WARRANTIES OF ANY KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations under the License.
 */
package io.aklivity.zilla.runtime.guard.jwt.internal;

import static java.nio.charset.StandardCharsets.US_ASCII;
import static java.nio.charset.StandardCharsets.UTF_8;

import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import org.agrona.LangUtil;

import io.aklivity.zilla.config.engine.GenericVaultConfig;
import io.aklivity.zilla.config.engine.VaultConfig;
import io.aklivity.zilla.config.engine.test.internal.vault.config.TestVaultOptionsConfig;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.test.internal.vault.TestVaultHandler;
import io.aklivity.zilla.runtime.engine.vault.SecretKeyManager;

final class JweBuilder
{
    static final String HEADER = "{\"alg\":\"vault-wrap\",\"enc\":\"A256GCM\",\"cty\":\"JWT\"}";

    static final String ALIAS = "jwe-kek";
    static final String OTHER_ALIAS = "jwe-other-kek";

    static final String SECRET_KEY_PEM =
        "-----BEGIN SECRET KEY-----\n" +
        "jOl3tg1ZDuqTrzB7WOVaUOEoezst8sz/ywPPbsGE8bA=\n" +
        "-----END SECRET KEY-----";

    static final String OTHER_SECRET_KEY_PEM =
        "-----BEGIN SECRET KEY-----\n" +
        "J5XxCYN3xHEx4qzx6juAdpYPDBhT11KBg2Y/LJz6AIE=\n" +
        "-----END SECRET KEY-----";

    private static final int CEK_LENGTH = 32;
    private static final int IV_LENGTH = 12;
    private static final int TAG_LENGTH_BITS = 128;
    private static final int WRAPPED_CAPACITY = 256;

    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();

    private final SecureRandom random = new SecureRandom();
    private final SecretKeyManager manager;

    JweBuilder()
    {
        VaultConfig vault = GenericVaultConfig.builder()
            .namespace("test")
            .name("vault0")
            .type("test")
            .options(TestVaultOptionsConfig.builder()
                .wrap(ALIAS, SECRET_KEY_PEM)
                .wrap(OTHER_ALIAS, OTHER_SECRET_KEY_PEM)
                .build())
            .build();

        this.manager = new TestVaultHandler(vault)
            .initSecretKeys(List.of(ALIAS, OTHER_ALIAS))
            .getSecretKeyManager();
    }

    SecretKeyManager manager()
    {
        return manager;
    }

    String encrypt(
        String alias,
        String header,
        String plaintext)
    {
        byte[] cek = new byte[CEK_LENGTH];
        random.nextBytes(cek);

        return assemble(cek, wrap(alias, cek), header, plaintext);
    }

    String encryptWithForgedKey(
        byte[] cek,
        byte[] encryptedKey,
        String header,
        String plaintext)
    {
        return assemble(cek, encryptedKey, header, plaintext);
    }

    private String assemble(
        byte[] cek,
        byte[] encryptedKey,
        String header,
        String plaintext)
    {
        byte[] iv = new byte[IV_LENGTH];
        random.nextBytes(iv);

        String protectedHeader = encode(header.getBytes(UTF_8));

        byte[] sealed = seal(cek, iv, protectedHeader, plaintext.getBytes(UTF_8));

        int ciphertextLength = sealed.length - TAG_LENGTH_BITS / Byte.SIZE;
        byte[] ciphertext = Arrays.copyOfRange(sealed, 0, ciphertextLength);
        byte[] tag = Arrays.copyOfRange(sealed, ciphertextLength, sealed.length);

        return String.join(".",
            protectedHeader,
            encode(encryptedKey),
            encode(iv),
            encode(ciphertext),
            encode(tag));
    }

    private byte[] wrap(
        String alias,
        byte[] cek)
    {
        MutableDirectBufferEx wrapped = new UnsafeBufferEx(new byte[WRAPPED_CAPACITY]);
        int length = manager.wrap(alias, new UnsafeBufferEx(cek), 0, cek.length, wrapped, 0);

        byte[] encryptedKey = new byte[length];
        wrapped.getBytes(0, encryptedKey);

        return encryptedKey;
    }

    private static byte[] seal(
        byte[] cek,
        byte[] iv,
        String protectedHeader,
        byte[] plaintext)
    {
        byte[] sealed = null;

        try
        {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(cek, "AES"), new GCMParameterSpec(TAG_LENGTH_BITS, iv));
            cipher.updateAAD(protectedHeader.getBytes(US_ASCII));
            sealed = cipher.doFinal(plaintext);
        }
        catch (GeneralSecurityException ex)
        {
            LangUtil.rethrowUnchecked(ex);
        }

        return sealed;
    }

    static String encode(
        byte[] bytes)
    {
        return ENCODER.encodeToString(bytes);
    }
}
