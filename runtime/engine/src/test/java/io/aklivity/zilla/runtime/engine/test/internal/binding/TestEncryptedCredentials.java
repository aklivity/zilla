/*
 * Copyright 2021-2026 Aklivity Inc.
 *
 * Aklivity licenses this file to you under the Apache License,
 * version 2.0 (the "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at:
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS, WITHOUT
 * WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the
 * License for the specific language governing permissions and limitations
 * under the License.
 */
package io.aklivity.zilla.runtime.engine.test.internal.binding;

import static java.nio.charset.StandardCharsets.US_ASCII;
import static java.nio.charset.StandardCharsets.UTF_8;

import java.io.StringReader;
import java.security.GeneralSecurityException;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import jakarta.json.Json;
import jakarta.json.JsonException;
import jakarta.json.JsonObject;
import jakarta.json.JsonReader;

import io.aklivity.zilla.config.engine.test.internal.binding.config.TestEncryptedCredentialsConfig;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.vault.SecretKeyManager;
import io.aklivity.zilla.runtime.engine.vault.SecretKeyManagerFactory;
import io.aklivity.zilla.runtime.engine.vault.VaultHandler;

final class TestEncryptedCredentials
{
    private static final JsonObject HEADER = Json.createObjectBuilder()
        .add("alg", "vault-wrap")
        .add("enc", "A256GCM")
        .add("cty", "JWT")
        .build();

    private static final int PARTS = 5;
    private static final int CEK_LENGTH = 32;
    private static final int IV_LENGTH = 12;
    private static final int TAG_LENGTH = 16;
    private static final int ENCRYPTED_KEY_MAX = 1024;

    private final SecretKeyManager manager;
    private final String plaintext;

    TestEncryptedCredentials(
        VaultHandler vault,
        TestEncryptedCredentialsConfig config)
    {
        SecretKeyManagerFactory factory = vault != null ? vault.initSecretKeys(List.of(config.secretKey)) : null;
        this.manager = factory != null ? factory.getSecretKeyManager() : null;
        this.plaintext = config.plaintext;
    }

    boolean verify(
        String credentials)
    {
        boolean verified = false;

        if (manager != null && credentials != null)
        {
            final String[] parts = credentials.split("\\.", -1);
            final MutableDirectBufferEx cek = new UnsafeBufferEx(new byte[ENCRYPTED_KEY_MAX]);

            try
            {
                verified = parts.length == PARTS && contract(parts[0]) && decrypts(parts, cek);
            }
            catch (GeneralSecurityException | IllegalArgumentException | JsonException ex)
            {
                verified = false;
            }
            finally
            {
                cek.setMemory(0, ENCRYPTED_KEY_MAX, (byte) 0);
            }
        }

        return verified;
    }

    private boolean decrypts(
        String[] parts,
        MutableDirectBufferEx cekBuffer) throws GeneralSecurityException
    {
        final Base64.Decoder decoder = Base64.getUrlDecoder();

        final byte[] encryptedKey = decoder.decode(parts[1]);
        final byte[] iv = decoder.decode(parts[2]);
        final byte[] ciphertext = decoder.decode(parts[3]);
        final byte[] tag = decoder.decode(parts[4]);

        boolean decrypted = false;

        if (encryptedKey.length <= ENCRYPTED_KEY_MAX && iv.length == IV_LENGTH && tag.length == TAG_LENGTH)
        {
            final int cekLength = manager.unwrap(new UnsafeBufferEx(encryptedKey), 0, encryptedKey.length, cekBuffer, 0);

            if (cekLength == CEK_LENGTH)
            {
                final byte[] cek = new byte[CEK_LENGTH];
                cekBuffer.getBytes(0, cek);

                try
                {
                    final Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
                    final GCMParameterSpec parameters = new GCMParameterSpec(TAG_LENGTH * Byte.SIZE, iv);
                    cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(cek, "AES"), parameters);
                    cipher.updateAAD(parts[0].getBytes(US_ASCII));

                    final byte[] sealed = Arrays.copyOf(ciphertext, ciphertext.length + tag.length);
                    System.arraycopy(tag, 0, sealed, ciphertext.length, tag.length);

                    decrypted = plaintext.equals(new String(cipher.doFinal(sealed), UTF_8));
                }
                finally
                {
                    Arrays.fill(cek, (byte) 0);
                }
            }
        }

        return decrypted;
    }

    private static boolean contract(
        String protectedHeader)
    {
        final String json = new String(Base64.getUrlDecoder().decode(protectedHeader), UTF_8);

        try (JsonReader reader = Json.createReader(new StringReader(json)))
        {
            return HEADER.equals(reader.readObject());
        }
    }
}
