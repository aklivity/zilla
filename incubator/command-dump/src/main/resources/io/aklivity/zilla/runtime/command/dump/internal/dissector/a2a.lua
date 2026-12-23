--[[

    Copyright 2021-2026 Aklivity Inc

    Licensed under the Aklivity Community License (the "License"); you may not use
    this file except in compliance with the License.  You may obtain a copy of the
    License at

      https://www.aklivity.io/aklivity-community-license/

    Unless required by applicable law or agreed to in writing, software
    distributed under the License is distributed on an "AS IS" BASIS, WITHOUT
    WARRANTIES OF ANY KIND, either express or implied.  See the License for the
    specific language governing permissions and limitations under the License.

]]
-- a2a dissector
A2A_ID = 0x17a278c5

local a2a_ext_begin_kinds = {
    [0] = "GET_AGENT_CARD",
    [1] = "SEND_MESSAGE",
    [2] = "SEND_STREAMING_MESSAGE",
    [3] = "GET_TASK",
    [4] = "LIST_TASKS",
    [5] = "CANCEL_TASK",
    [6] = "SUBSCRIBE_TO_TASK",
    [7] = "CREATE_TASK_PUSH_NOTIFICATION_CONFIG",
    [8] = "GET_TASK_PUSH_NOTIFICATION_CONFIG",
    [9] = "LIST_TASK_PUSH_NOTIFICATION_CONFIGS",
    [10] = "DELETE_TASK_PUSH_NOTIFICATION_CONFIG",
    [11] = "GET_EXTENDED_AGENT_CARD",
    [12] = "PUSH_NOTIFICATION",
    [13] = "LIST_PUSH_NOTIFICATIONS",
}

local a2a_ext_data_kinds = {
    [0] = "TASK",
    [1] = "MESSAGE",
    [2] = "STATUS_UPDATE",
    [3] = "ARTIFACT_UPDATE",
    [4] = "PUSH_OFFER",
}

local a2a_ext_reset_kinds = {
    [0] = "BEARER",
    [1] = "ERROR",
}

local a2a_ext_challenge_kinds = {
    [0] = "REQUEST",
}

local a2a_ext_flush_kinds = {
    [0] = "CALLBACK",
}

local a2a_ext_task_states = {
    [0] = "UNSPECIFIED",
    [1] = "SUBMITTED",
    [2] = "WORKING",
    [3] = "COMPLETED",
    [4] = "FAILED",
    [5] = "CANCELED",
    [6] = "INPUT_REQUIRED",
    [7] = "REJECTED",
    [8] = "AUTH_REQUIRED",
}

local a2a_ext_flags = {
    [0] = "UNSPECIFIED",
    [1] = "FALSE",
    [2] = "TRUE",
}

local a2a_ext_bearer_errors = {
    [0] = "INVALID_REQUEST",
    [1] = "INVALID_TOKEN",
    [2] = "INSUFFICIENT_SCOPE",
}

add_field("a2a_ext_begin_kind", ProtoField.uint8("zilla.a2a_ext.begin_kind", "Kind", base.DEC, a2a_ext_begin_kinds))
add_field("a2a_ext_data_kind", ProtoField.uint8("zilla.a2a_ext.data_kind", "Kind", base.DEC, a2a_ext_data_kinds))
add_field("a2a_ext_reset_kind", ProtoField.uint8("zilla.a2a_ext.reset_kind", "Kind", base.DEC, a2a_ext_reset_kinds))
add_field("a2a_ext_challenge_kind", ProtoField.uint8("zilla.a2a_ext.challenge_kind", "Kind", base.DEC, a2a_ext_challenge_kinds))
add_field("a2a_ext_flush_kind", ProtoField.uint8("zilla.a2a_ext.flush_kind", "Kind", base.DEC, a2a_ext_flush_kinds))
add_field("a2a_ext_agent_length", ProtoField.int16("zilla.a2a_ext.agent_length", "Length", base.DEC))
add_field("a2a_ext_agent", ProtoField.string("zilla.a2a_ext.agent", "Agent", base.NONE))
add_field("a2a_ext_extensions_length", ProtoField.int16("zilla.a2a_ext.extensions_length", "Length", base.DEC))
add_field("a2a_ext_extensions", ProtoField.string("zilla.a2a_ext.extensions", "Extensions", base.NONE))
add_field("a2a_ext_task_id_length", ProtoField.int16("zilla.a2a_ext.task_id_length", "Length", base.DEC))
add_field("a2a_ext_task_id", ProtoField.string("zilla.a2a_ext.task_id", "Task ID", base.NONE))
add_field("a2a_ext_context_id_length", ProtoField.int16("zilla.a2a_ext.context_id_length", "Length", base.DEC))
add_field("a2a_ext_context_id", ProtoField.string("zilla.a2a_ext.context_id", "Context ID", base.NONE))
add_field("a2a_ext_message_id_length", ProtoField.int16("zilla.a2a_ext.message_id_length", "Length", base.DEC))
add_field("a2a_ext_message_id", ProtoField.string("zilla.a2a_ext.message_id", "Message ID", base.NONE))
add_field("a2a_ext_artifact_id_length", ProtoField.int16("zilla.a2a_ext.artifact_id_length", "Length", base.DEC))
add_field("a2a_ext_artifact_id", ProtoField.string("zilla.a2a_ext.artifact_id", "Artifact ID", base.NONE))
add_field("a2a_ext_content_length", ProtoField.int32("zilla.a2a_ext.content_length", "Content Length", base.DEC))
add_field("a2a_ext_timeout", ProtoField.int64("zilla.a2a_ext.timeout", "Timeout", base.DEC))
add_field("a2a_ext_authorization_callback_length", ProtoField.int16("zilla.a2a_ext.authorization_callback_length", "Length",
        base.DEC))
add_field("a2a_ext_authorization_callback", ProtoField.string("zilla.a2a_ext.authorization_callback", "Authorization Callback",
        base.NONE))
add_field("a2a_ext_state", ProtoField.uint8("zilla.a2a_ext.state", "State", base.DEC, a2a_ext_task_states))
add_field("a2a_ext_deferred", ProtoField.int32("zilla.a2a_ext.deferred", "Deferred", base.DEC))
add_field("a2a_ext_append", ProtoField.uint8("zilla.a2a_ext.append", "Append", base.DEC, a2a_ext_flags))
add_field("a2a_ext_last_chunk", ProtoField.uint8("zilla.a2a_ext.last_chunk", "Last Chunk", base.DEC, a2a_ext_flags))
add_field("a2a_ext_realm_length", ProtoField.int16("zilla.a2a_ext.realm_length", "Length", base.DEC))
add_field("a2a_ext_realm", ProtoField.string("zilla.a2a_ext.realm", "Realm", base.NONE))
add_field("a2a_ext_scopes_length", ProtoField.int16("zilla.a2a_ext.scopes_length", "Length", base.DEC))
add_field("a2a_ext_scopes", ProtoField.string("zilla.a2a_ext.scopes", "Scopes", base.NONE))
add_field("a2a_ext_bearer_error", ProtoField.uint8("zilla.a2a_ext.bearer_error", "Error", base.DEC, a2a_ext_bearer_errors))
add_field("a2a_ext_code", ProtoField.int32("zilla.a2a_ext.code", "Code", base.DEC))
add_field("a2a_ext_message_length", ProtoField.int16("zilla.a2a_ext.message_length", "Length", base.DEC))
add_field("a2a_ext_message", ProtoField.string("zilla.a2a_ext.message", "Message", base.NONE))
add_field("a2a_ext_challenge_id_length", ProtoField.int16("zilla.a2a_ext.challenge_id_length", "Length", base.DEC))
add_field("a2a_ext_challenge_id", ProtoField.string("zilla.a2a_ext.challenge_id", "ID", base.NONE))
add_field("a2a_ext_url_length", ProtoField.int16("zilla.a2a_ext.url_length", "Length", base.DEC))
add_field("a2a_ext_url", ProtoField.string("zilla.a2a_ext.url", "URL", base.NONE))
add_field("a2a_ext_config_id_length", ProtoField.int16("zilla.a2a_ext.config_id_length", "Length", base.DEC))
add_field("a2a_ext_config_id", ProtoField.string("zilla.a2a_ext.config_id", "Config ID", base.NONE))
add_field("a2a_ext_push_id_length", ProtoField.int16("zilla.a2a_ext.push_id_length", "Length", base.DEC))
add_field("a2a_ext_push_id", ProtoField.string("zilla.a2a_ext.push_id", "Push ID", base.NONE))
add_field("a2a_ext_resume_length", ProtoField.int32("zilla.a2a_ext.resume_length", "Length", base.DEC))
add_field("a2a_ext_resume", ProtoField.bytes("zilla.a2a_ext.resume", "Resume", base.NONE))

function handle_a2a_extension(buffer, offset, ext_subtree, frame_type_id)
    if frame_type_id == BEGIN_ID then
        handle_a2a_begin_extension(buffer, offset, ext_subtree)
    elseif frame_type_id == DATA_ID then
        handle_a2a_data_extension(buffer, offset, ext_subtree)
    elseif frame_type_id == RESET_ID then
        handle_a2a_reset_extension(buffer, offset, ext_subtree)
    elseif frame_type_id == CHALLENGE_ID then
        handle_a2a_challenge_extension(buffer, offset, ext_subtree)
    elseif frame_type_id == FLUSH_ID then
        handle_a2a_flush_extension(buffer, offset, ext_subtree)
    end
end

function dissect_a2a_string(buffer, offset, ext_subtree, label_format, field_length, field_text)
    local length, slice_length, slice_text = dissect_length_value(buffer, offset, 2)
    add_string_as_subtree(buffer(offset, length), ext_subtree, label_format, slice_length, slice_text, field_length, field_text)
    return offset + length
end

function dissect_a2a_octets(buffer, offset, ext_subtree, label, field_length, field_bytes)
    local slice_length = buffer(offset, 4)
    local length = math.max(slice_length:le_int(), 0)
    local subtree = ext_subtree:add(zilla_protocol, buffer(offset, 4 + length), label)
    subtree:add_le(field_length, slice_length)
    if length > 0 then
        subtree:add(field_bytes, buffer(offset + 4, length))
    end
    return offset + 4 + length
end

function dissect_a2a_int32(buffer, offset, ext_subtree, field)
    ext_subtree:add_le(field, buffer(offset, 4))
    return offset + 4
end

function dissect_a2a_int64(buffer, offset, ext_subtree, field)
    ext_subtree:add_le(field, buffer(offset, 8))
    return offset + 8
end

function dissect_a2a_uint8(buffer, offset, ext_subtree, field)
    ext_subtree:add_le(field, buffer(offset, 1))
    return offset + 1
end

function handle_a2a_begin_extension(buffer, offset, ext_subtree)
    local slice_kind = buffer(offset, 1)
    local kind = slice_kind:le_uint()
    ext_subtree:add_le(fields.a2a_ext_begin_kind, slice_kind)
    local next_offset = offset + 1
    next_offset = dissect_a2a_string(buffer, next_offset, ext_subtree, "Agent: %s",
        fields.a2a_ext_agent_length, fields.a2a_ext_agent)
    if kind ~= 0 and kind ~= 13 then
        next_offset = dissect_a2a_string(buffer, next_offset, ext_subtree, "Extensions: %s",
            fields.a2a_ext_extensions_length, fields.a2a_ext_extensions)
    end
    if kind == 3 or (kind >= 5 and kind <= 10) or kind == 12 then
        next_offset = dissect_a2a_string(buffer, next_offset, ext_subtree, "Task ID: %s",
            fields.a2a_ext_task_id_length, fields.a2a_ext_task_id)
    end
    if kind == 12 then
        next_offset = dissect_a2a_string(buffer, next_offset, ext_subtree, "Config ID: %s",
            fields.a2a_ext_config_id_length, fields.a2a_ext_config_id)
        next_offset = dissect_a2a_string(buffer, next_offset, ext_subtree, "Push ID: %s",
            fields.a2a_ext_push_id_length, fields.a2a_ext_push_id)
        dissect_a2a_octets(buffer, next_offset, ext_subtree, "Resume",
            fields.a2a_ext_resume_length, fields.a2a_ext_resume)
    elseif kind ~= 13 then
        if kind >= 1 and kind <= 10 then
            next_offset = dissect_a2a_int32(buffer, next_offset, ext_subtree, fields.a2a_ext_content_length)
        end
        next_offset = dissect_a2a_int64(buffer, next_offset, ext_subtree, fields.a2a_ext_timeout)
        if kind == 1 or kind == 2 then
            next_offset = dissect_a2a_string(buffer, next_offset, ext_subtree, "Authorization Callback: %s",
                fields.a2a_ext_authorization_callback_length, fields.a2a_ext_authorization_callback)
            next_offset = dissect_a2a_string(buffer, next_offset, ext_subtree, "Config ID: %s",
                fields.a2a_ext_config_id_length, fields.a2a_ext_config_id)
            next_offset = dissect_a2a_string(buffer, next_offset, ext_subtree, "Push ID: %s",
                fields.a2a_ext_push_id_length, fields.a2a_ext_push_id)
            dissect_a2a_octets(buffer, next_offset, ext_subtree, "Resume",
                fields.a2a_ext_resume_length, fields.a2a_ext_resume)
        end
    end
end

function handle_a2a_data_extension(buffer, offset, ext_subtree)
    local slice_kind = buffer(offset, 1)
    local kind = slice_kind:le_uint()
    ext_subtree:add_le(fields.a2a_ext_data_kind, slice_kind)
    local next_offset = offset + 1
    if kind == 4 then
        next_offset = dissect_a2a_string(buffer, next_offset, ext_subtree, "Push ID: %s",
            fields.a2a_ext_push_id_length, fields.a2a_ext_push_id)
        next_offset = dissect_a2a_string(buffer, next_offset, ext_subtree, "Agent: %s",
            fields.a2a_ext_agent_length, fields.a2a_ext_agent)
        next_offset = dissect_a2a_string(buffer, next_offset, ext_subtree, "Task ID: %s",
            fields.a2a_ext_task_id_length, fields.a2a_ext_task_id)
        dissect_a2a_octets(buffer, next_offset, ext_subtree, "Resume",
            fields.a2a_ext_resume_length, fields.a2a_ext_resume)
    elseif kind == 1 then
        next_offset = dissect_a2a_string(buffer, next_offset, ext_subtree, "Task ID: %s",
            fields.a2a_ext_task_id_length, fields.a2a_ext_task_id)
        next_offset = dissect_a2a_string(buffer, next_offset, ext_subtree, "Context ID: %s",
            fields.a2a_ext_context_id_length, fields.a2a_ext_context_id)
        next_offset = dissect_a2a_string(buffer, next_offset, ext_subtree, "Message ID: %s",
            fields.a2a_ext_message_id_length, fields.a2a_ext_message_id)
    else
        next_offset = dissect_a2a_string(buffer, next_offset, ext_subtree, "Task ID: %s",
            fields.a2a_ext_task_id_length, fields.a2a_ext_task_id)
        next_offset = dissect_a2a_string(buffer, next_offset, ext_subtree, "Context ID: %s",
            fields.a2a_ext_context_id_length, fields.a2a_ext_context_id)
        if kind == 3 then
            next_offset = dissect_a2a_string(buffer, next_offset, ext_subtree, "Artifact ID: %s",
                fields.a2a_ext_artifact_id_length, fields.a2a_ext_artifact_id)
            next_offset = dissect_a2a_uint8(buffer, next_offset, ext_subtree, fields.a2a_ext_append)
            next_offset = dissect_a2a_uint8(buffer, next_offset, ext_subtree, fields.a2a_ext_last_chunk)
        else
            next_offset = dissect_a2a_uint8(buffer, next_offset, ext_subtree, fields.a2a_ext_state)
            next_offset = dissect_a2a_string(buffer, next_offset, ext_subtree, "Message ID: %s",
                fields.a2a_ext_message_id_length, fields.a2a_ext_message_id)
        end
    end
    if kind ~= 4 then
        dissect_a2a_int32(buffer, next_offset, ext_subtree, fields.a2a_ext_deferred)
    end
end

function handle_a2a_reset_extension(buffer, offset, ext_subtree)
    local slice_kind = buffer(offset, 1)
    local kind = slice_kind:le_uint()
    ext_subtree:add_le(fields.a2a_ext_reset_kind, slice_kind)
    local next_offset = offset + 1
    if kind == 0 then
        next_offset = dissect_a2a_string(buffer, next_offset, ext_subtree, "Realm: %s",
            fields.a2a_ext_realm_length, fields.a2a_ext_realm)
        next_offset = dissect_a2a_string(buffer, next_offset, ext_subtree, "Scopes: %s",
            fields.a2a_ext_scopes_length, fields.a2a_ext_scopes)
        dissect_a2a_uint8(buffer, next_offset, ext_subtree, fields.a2a_ext_bearer_error)
    elseif kind == 1 then
        next_offset = dissect_a2a_int32(buffer, next_offset, ext_subtree, fields.a2a_ext_code)
        dissect_a2a_string(buffer, next_offset, ext_subtree, "Message: %s",
            fields.a2a_ext_message_length, fields.a2a_ext_message)
    end
end

function handle_a2a_challenge_extension(buffer, offset, ext_subtree)
    ext_subtree:add_le(fields.a2a_ext_challenge_kind, buffer(offset, 1))
    local next_offset = dissect_a2a_string(buffer, offset + 1, ext_subtree, "ID: %s",
        fields.a2a_ext_challenge_id_length, fields.a2a_ext_challenge_id)
    dissect_a2a_string(buffer, next_offset, ext_subtree, "URL: %s",
        fields.a2a_ext_url_length, fields.a2a_ext_url)
end

function handle_a2a_flush_extension(buffer, offset, ext_subtree)
    ext_subtree:add_le(fields.a2a_ext_flush_kind, buffer(offset, 1))
    dissect_a2a_string(buffer, offset + 1, ext_subtree, "URL: %s",
        fields.a2a_ext_url_length, fields.a2a_ext_url)
end

register_dissector(A2A_ID, "a2a", handle_a2a_extension)
