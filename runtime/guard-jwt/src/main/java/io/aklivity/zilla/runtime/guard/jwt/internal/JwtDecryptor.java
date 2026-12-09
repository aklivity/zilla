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

import java.io.StringReader;
import java.security.GeneralSecurityException;
import java.util.Arrays;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import jakarta.json.Json;
import jakarta.json.JsonException;
import jakarta.json.JsonObject;
import jakarta.json.JsonReader;
import jakarta.json.JsonValue;

import org.agrona.LangUtil;

import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.vault.SecretKeyManager;

final class JwtDecryptor
{
    static final int JWE_PARTS = 5;

    private static final String ALG = "vault-wrap";
    private static final String ENC = "A256GCM";
    private static final String TRANSFORM = "AES/GCM/NoPadding";

    private static final int CEK_LENGTH = 32;
    private static final int IV_LENGTH = 12;
    private static final int TAG_LENGTH = 16;
    private static final int ENCRYPTED_KEY_MAX = 1024;

    private final SecretKeyManager manager;
    private final Cipher cipher;
    private final Base64.Decoder decoder = Base64.getUrlDecoder();
    private final MutableDirectBufferEx cekBuffer = new UnsafeBufferEx(new byte[ENCRYPTED_KEY_MAX]);
    private final byte[] cek = new byte[CEK_LENGTH];

    JwtDecryptor(
        SecretKeyManager manager)
    {
        this.manager = manager;
        this.cipher = newCipher();
    }

    static boolean encrypted(
        String credentials)
    {
        int dots = 0;
        for (int index = credentials.indexOf('.'); index != -1; index = credentials.indexOf('.', index + 1))
        {
            dots++;
        }

        return dots == JWE_PARTS - 1;
    }

    String decrypt(
        String credentials)
    {
        String plaintext = null;

        try
        {
            String[] parts = credentials.split("\\.", -1);

            if (parts.length == JWE_PARTS && supported(parts[0]))
            {
                byte[] encryptedKey = decoder.decode(parts[1]);
                byte[] iv = decoder.decode(parts[2]);
                byte[] ciphertext = decoder.decode(parts[3]);
                byte[] tag = decoder.decode(parts[4]);

                int cekLength = iv.length == IV_LENGTH && tag.length == TAG_LENGTH && encryptedKey.length <= ENCRYPTED_KEY_MAX
                    ? manager.unwrap(new UnsafeBufferEx(encryptedKey), 0, encryptedKey.length, cekBuffer, 0)
                    : -1;

                if (cekLength == CEK_LENGTH)
                {
                    cekBuffer.getBytes(0, cek);

                    GCMParameterSpec parameters = new GCMParameterSpec(TAG_LENGTH * Byte.SIZE, iv);
                    // codeql[java/static-initialization-vector]: decrypting, the iv is read from the token
                    cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(cek, "AES"), parameters);
                    cipher.updateAAD(parts[0].getBytes(US_ASCII));

                    byte[] sealed = Arrays.copyOf(ciphertext, ciphertext.length + tag.length);
                    System.arraycopy(tag, 0, sealed, ciphertext.length, tag.length);
                    plaintext = new String(cipher.doFinal(sealed), UTF_8);
                }
            }
        }
        catch (GeneralSecurityException | IllegalArgumentException | IndexOutOfBoundsException ex)
        {
            plaintext = null;
        }
        finally
        {
            Arrays.fill(cek, (byte) 0);
            cekBuffer.setMemory(0, ENCRYPTED_KEY_MAX, (byte) 0);
        }

        return plaintext;
    }

    private boolean supported(
        String protectedHeader)
    {
        boolean supported = false;

        try (JsonReader reader = Json.createReader(new StringReader(new String(decoder.decode(protectedHeader), UTF_8))))
        {
            JsonObject header = reader.readObject();

            supported = ALG.equals(string(header, "alg")) &&
                        ENC.equals(string(header, "enc")) &&
                        !header.containsKey("crit") &&
                        !header.containsKey("zip");
        }
        catch (JsonException | IllegalArgumentException | ClassCastException ex)
        {
            supported = false;
        }

        return supported;
    }

    private static String string(
        JsonObject header,
        String name)
    {
        JsonValue value = header.get(name);

        return value != null && value.getValueType() == JsonValue.ValueType.STRING ? header.getString(name) : null;
    }

    private static Cipher newCipher()
    {
        Cipher cipher = null;

        try
        {
            cipher = Cipher.getInstance(TRANSFORM);
        }
        catch (GeneralSecurityException ex)
        {
            LangUtil.rethrowUnchecked(ex);
        }

        return cipher;
    }
}
