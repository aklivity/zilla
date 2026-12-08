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
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.greaterThan;

import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import org.junit.Test;

import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

public class JweBuilderTest
{
    @Test
    public void shouldProduceCompactJweWithFixedWireFormat() throws Exception
    {
        JweBuilder builder = new JweBuilder();

        String jwe = builder.encrypt(JweBuilder.ALIAS, JweBuilder.HEADER, "inner.jwt.value");

        String[] parts = jwe.split("\\.");
        assertThat(parts.length, equalTo(5));

        Base64.Decoder decoder = Base64.getUrlDecoder();
        assertThat(new String(decoder.decode(parts[0]), UTF_8), equalTo(JweBuilder.HEADER));

        byte[] encryptedKey = decoder.decode(parts[1]);
        byte[] iv = decoder.decode(parts[2]);
        byte[] ciphertext = decoder.decode(parts[3]);
        byte[] tag = decoder.decode(parts[4]);
        assertThat(iv.length, equalTo(12));
        assertThat(tag.length, equalTo(16));
        assertThat(ciphertext.length, greaterThan(0));

        MutableDirectBufferEx cek = new UnsafeBufferEx(new byte[64]);
        int cekLength = builder.manager().unwrap(new UnsafeBufferEx(encryptedKey), 0, encryptedKey.length, cek, 0);
        assertThat(cekLength, equalTo(32));

        byte[] key = new byte[cekLength];
        cek.getBytes(0, key);

        byte[] sealed = new byte[ciphertext.length + tag.length];
        System.arraycopy(ciphertext, 0, sealed, 0, ciphertext.length);
        System.arraycopy(tag, 0, sealed, ciphertext.length, tag.length);

        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
        cipher.updateAAD(parts[0].getBytes(US_ASCII));

        assertThat(new String(cipher.doFinal(sealed), UTF_8), equalTo("inner.jwt.value"));
    }
}
