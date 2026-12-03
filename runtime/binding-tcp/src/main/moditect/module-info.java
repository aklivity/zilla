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
module io.aklivity.zilla.runtime.binding.tcp
{
    requires jdk.net;
    requires io.aklivity.zilla.runtime.engine;
    requires io.aklivity.zilla.config.binding.tcp;

    exports io.aklivity.zilla.runtime.binding.tcp.ext;

    uses io.aklivity.zilla.runtime.binding.tcp.ext.TcpServerExtSpi;

    provides io.aklivity.zilla.runtime.engine.binding.BindingFactorySpi
        with io.aklivity.zilla.runtime.binding.tcp.internal.TcpBindingFactorySpi;

    provides io.aklivity.zilla.runtime.engine.event.EventFormatterFactorySpi
        with io.aklivity.zilla.runtime.binding.tcp.internal.TcpEventFormatterFactory;
}
