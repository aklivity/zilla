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
package io.aklivity.zilla.runtime.binding.kafka.a2a.internal.config;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class KafkaA2aCredentials
{
    private static final String PLACEHOLDER = "{credentials}";
    private static final String TOKEN = "(?<credentials>[^\\s]+)";

    private final String prefix;
    private final String suffix;
    private final Pattern pattern;

    public KafkaA2aCredentials(
        String expression)
    {
        final int placeholder = expression.indexOf(PLACEHOLDER);

        this.prefix = expression.substring(0, placeholder);
        this.suffix = expression.substring(placeholder + PLACEHOLDER.length());
        this.pattern = Pattern.compile(Pattern.quote(prefix) + TOKEN + Pattern.quote(suffix));
    }

    public String format(
        String token)
    {
        return prefix + token + suffix;
    }

    public String extract(
        String credentials)
    {
        final Matcher matcher = credentials != null ? pattern.matcher(credentials) : null;

        return matcher != null && matcher.matches() ? matcher.group("credentials") : null;
    }
}
