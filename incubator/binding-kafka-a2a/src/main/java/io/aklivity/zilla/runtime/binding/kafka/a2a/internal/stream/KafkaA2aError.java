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
package io.aklivity.zilla.runtime.binding.kafka.a2a.internal.stream;

final class KafkaA2aError
{
    static final int INVALID_REQUEST_CODE = -32600;
    static final String INVALID_REQUEST_MESSAGE = "Invalid Request";
    static final int UNAUTHORIZED_CODE = -32000;
    static final String UNAUTHORIZED_MESSAGE = "Unauthorized";
    static final int PUSH_NOT_SUPPORTED_CODE = -32003;
    static final String PUSH_NOT_SUPPORTED_MESSAGE = "Push Notification is not supported";
    static final int INTERNAL_ERROR_CODE = -32603;
    static final String INTERNAL_ERROR_MESSAGE = "Internal error";
    static final String REPLY_TOO_LARGE_MESSAGE = "Reply too large";

    private KafkaA2aError()
    {
    }
}
