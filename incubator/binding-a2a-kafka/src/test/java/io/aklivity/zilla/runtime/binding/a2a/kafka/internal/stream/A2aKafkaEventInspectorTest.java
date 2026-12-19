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
package io.aklivity.zilla.runtime.binding.a2a.kafka.internal.stream;

import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.stream.A2aKafkaEventInspector.KIND_ERROR;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.stream.A2aKafkaEventInspector.NO_KIND;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aDataExFW.KIND_ARTIFACT_UPDATE;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aDataExFW.KIND_MESSAGE;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aDataExFW.KIND_STATUS_UPDATE;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aDataExFW.KIND_TASK;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.config.A2aKafkaReplyShape;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.A2aFlag;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.A2aTaskState;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

public class A2aKafkaEventInspectorTest
{
    private final A2aKafkaEventInspector inspector = new A2aKafkaEventInspector();

    @Test
    public void shouldInspectWrappedTask()
    {
        assertTrue(inspect(true,
            "{\"task\":{\"id\":\"t-1\",\"contextId\":\"c-1\",\"status\":{\"state\":\"TASK_STATE_WORKING\"," +
            "\"message\":{\"messageId\":\"m-1\"}},\"history\":[{\"messageId\":\"m-0\"}]}}"));

        assertEquals(KIND_TASK, inspector.kind);
        assertEquals("t-1", inspector.taskId);
        assertEquals("c-1", inspector.contextId);
        assertEquals(A2aTaskState.WORKING, inspector.state);
        assertEquals("m-1", inspector.messageId);
        assertFalse(inspector.terminal());
    }

    @Test
    public void shouldInspectUnwrappedTask()
    {
        assertTrue(inspect(false, "{\"id\":\"t-1\",\"status\":{\"state\":\"TASK_STATE_COMPLETED\"}}"));

        assertEquals(KIND_TASK, inspector.kind);
        assertEquals("t-1", inspector.taskId);
        assertNull(inspector.contextId);
        assertEquals(A2aTaskState.COMPLETED, inspector.state);
        assertTrue(inspector.terminal());
    }

    @Test
    public void shouldInspectMessage()
    {
        assertTrue(inspect(true, "{\"message\":{\"messageId\":\"m-1\",\"taskId\":\"t-1\",\"contextId\":\"c-1\"}}"));

        assertEquals(KIND_MESSAGE, inspector.kind);
        assertEquals("m-1", inspector.messageId);
        assertEquals("t-1", inspector.taskId);
        assertEquals("c-1", inspector.contextId);
    }

    @Test
    public void shouldInspectStatusUpdate()
    {
        assertTrue(inspect(true,
            "{\"statusUpdate\":{\"taskId\":\"t-1\",\"contextId\":\"c-1\",\"status\":{\"state\":\"TASK_STATE_FAILED\"}}}"));

        assertEquals(KIND_STATUS_UPDATE, inspector.kind);
        assertEquals(A2aTaskState.FAILED, inspector.state);
        assertTrue(inspector.terminal());
    }

    @Test
    public void shouldInspectArtifactUpdate()
    {
        assertTrue(inspect(true,
            "{\"artifactUpdate\":{\"taskId\":\"t-1\",\"artifact\":{\"artifactId\":\"a-1\"},\"append\":true," +
            "\"lastChunk\":false}}"));

        assertEquals(KIND_ARTIFACT_UPDATE, inspector.kind);
        assertEquals("a-1", inspector.artifactId);
        assertEquals(A2aFlag.TRUE, inspector.append);
        assertEquals(A2aFlag.FALSE, inspector.lastChunk);
    }

    @Test
    public void shouldDefaultUnknownState()
    {
        assertTrue(inspect(true, "{\"task\":{\"id\":\"t-1\",\"status\":{\"state\":\"TASK_STATE_UNKNOWN\"}}}"));

        assertEquals(A2aTaskState.UNSPECIFIED, inspector.state);
    }

    @Test
    public void shouldInspectError()
    {
        assertTrue(inspect(true, "{\"code\":-32602,\"message\":\"Invalid params\"}"));

        assertEquals(KIND_ERROR, inspector.kind);
        assertEquals(-32602, inspector.errorCode);
        assertEquals("Invalid params", inspector.errorMessage);
    }

    @Test
    public void shouldInspectErrorWithData()
    {
        assertTrue(inspect(true,
            "{\"message\":\"Invalid params\",\"data\":{\"code\":1,\"message\":\"nested\"},\"code\":-32602}"));

        assertEquals(KIND_ERROR, inspector.kind);
        assertEquals(-32602, inspector.errorCode);
        assertEquals("Invalid params", inspector.errorMessage);
    }

    @Test
    public void shouldNotInspectErrorWithoutCode()
    {
        assertTrue(inspect(true, "{\"message\":\"Invalid params\"}"));

        assertEquals(KIND_MESSAGE, inspector.kind);
        assertEquals(A2aKafkaEventInspector.NO_CODE, inspector.errorCode);
    }

    @Test
    public void shouldNotInspectNestedMessageAsError()
    {
        assertTrue(inspect(true, "{\"message\":{\"messageId\":\"m-1\"},\"code\":1}"));

        assertEquals(KIND_MESSAGE, inspector.kind);
        assertNull(inspector.errorMessage);
    }

    @Test
    public void shouldInspectUnwrappedError()
    {
        assertTrue(inspect(false, "{\"code\":-32001,\"message\":\"Task not found\"}"));

        assertEquals(KIND_ERROR, inspector.kind);
        assertEquals(-32001, inspector.errorCode);
        assertEquals("Task not found", inspector.errorMessage);
    }

    @Test
    public void shouldNotInspectUnwrappedTaskAsError()
    {
        assertTrue(inspect(false, "{\"id\":\"t-1\",\"contextId\":\"c-1\",\"status\":{\"state\":\"TASK_STATE_WORKING\"}}"));

        assertEquals(KIND_TASK, inspector.kind);
    }

    @Test
    public void shouldRejectUnknownKind()
    {
        assertFalse(inspect(true, "{\"other\":{\"id\":\"t-1\"}}"));
    }

    @Test
    public void shouldRejectMalformed()
    {
        assertFalse(inspect(true, "{\"task\":{\"id\":"));
    }

    @Test
    public void shouldPassThroughListTasksResponse()
    {
        assertTrue(inspectPlain("{\"tasks\":[{\"id\":\"t-1\",\"contextId\":\"c-1\"," +
            "\"status\":{\"state\":\"TASK_STATE_COMPLETED\"}}],\"nextPageToken\":\"\",\"pageSize\":10,\"totalSize\":1}"));

        assertEquals(NO_KIND, inspector.kind);
        assertNull(inspector.taskId);
    }

    @Test
    public void shouldPassThroughTaskPushNotificationConfig()
    {
        assertTrue(inspectPlain("{\"id\":\"cfg-1\",\"taskId\":\"t-1\",\"url\":\"https://example.com/hook\"}"));

        assertEquals(NO_KIND, inspector.kind);
        assertNull(inspector.taskId);
    }

    @Test
    public void shouldInspectPlainError()
    {
        assertTrue(inspectPlain("{\"code\":-32001,\"message\":\"Task not found\"}"));

        assertEquals(KIND_ERROR, inspector.kind);
        assertEquals(-32001, inspector.errorCode);
        assertEquals("Task not found", inspector.errorMessage);
    }

    @Test
    public void shouldNotInspectPlainBodyAsError()
    {
        assertTrue(inspectPlain("{\"tasks\":[],\"nextPageToken\":\"\",\"pageSize\":10,\"totalSize\":0}"));
        assertEquals(NO_KIND, inspector.kind);

        assertTrue(inspectPlain("{\"id\":\"cfg-1\",\"taskId\":\"t-1\",\"url\":\"https://example.com/hook\"}"));
        assertEquals(NO_KIND, inspector.kind);
    }

    @Test
    public void shouldNotInspectNonIntegerCodeAsError()
    {
        assertTrue(inspectPlain("{\"code\":1.5,\"message\":\"Task not found\"}"));
        assertEquals(NO_KIND, inspector.kind);

        assertTrue(inspect(false, "{\"code\":1.5,\"message\":\"Task not found\"}"));
        assertEquals(KIND_TASK, inspector.kind);
    }

    @Test
    public void shouldNotInspectNonStringMessageAsError()
    {
        assertTrue(inspectPlain("{\"code\":-32001,\"message\":{\"text\":\"Task not found\"}}"));
        assertEquals(NO_KIND, inspector.kind);

        assertTrue(inspectPlain("{\"code\":\"-32001\",\"message\":\"Task not found\"}"));
        assertEquals(NO_KIND, inspector.kind);
    }

    @Test
    public void shouldRejectMalformedPlain()
    {
        assertFalse(inspectPlain("{\"tasks\":["));
    }

    @Test
    public void shouldInspectHeadOfTruncatedArtifactUpdate()
    {
        final byte[] bytes = ("{\"artifactUpdate\":{\"taskId\":\"t-1\",\"contextId\":\"c-1\"," +
            "\"artifact\":{\"artifactId\":\"a-1\",\"parts\":[{\"text\":\"Partly clo").getBytes(UTF_8);

        assertFalse(inspector.inspect(A2aKafkaReplyShape.WRAPPED, new UnsafeBufferEx(bytes), 0, bytes.length));
        assertTrue(inspector.inspectHead(A2aKafkaReplyShape.WRAPPED, new UnsafeBufferEx(bytes), 0, bytes.length));

        assertEquals(KIND_ARTIFACT_UPDATE, inspector.kind);
        assertEquals("t-1", inspector.taskId);
        assertEquals("c-1", inspector.contextId);
        assertEquals("a-1", inspector.artifactId);
    }

    @Test
    public void shouldNotInspectHeadBeforeEventKind()
    {
        final byte[] bytes = "{\"artif".getBytes(UTF_8);

        assertFalse(inspector.inspectHead(A2aKafkaReplyShape.WRAPPED, new UnsafeBufferEx(bytes), 0, bytes.length));
        assertEquals(NO_KIND, inspector.kind);
    }

    private boolean inspect(
        boolean wrapped,
        String json)
    {
        return inspect(wrapped ? A2aKafkaReplyShape.WRAPPED : A2aKafkaReplyShape.DIRECT, json);
    }

    private boolean inspectPlain(
        String json)
    {
        return inspect(A2aKafkaReplyShape.PLAIN, json);
    }

    private boolean inspect(
        A2aKafkaReplyShape shape,
        String json)
    {
        final byte[] bytes = json.getBytes(UTF_8);
        return inspector.inspect(shape, new UnsafeBufferEx(bytes), 0, bytes.length);
    }
}
