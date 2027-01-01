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
package io.aklivity.zilla.runtime.engine.internal.registry;

import static io.aklivity.zilla.runtime.engine.guard.GuardHandler.NEEDS_PREAUTHORIZE;
import static io.aklivity.zilla.runtime.engine.guard.GuardHandler.NOT_AUTHORIZED;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

import org.junit.Test;

import io.aklivity.zilla.config.engine.GenericGuardConfig;
import io.aklivity.zilla.config.engine.GuardConfig;
import io.aklivity.zilla.runtime.engine.guard.GuardContext;
import io.aklivity.zilla.runtime.engine.guard.GuardHandler;
import io.aklivity.zilla.runtime.engine.test.internal.guard.TestGuardConfig;
import io.aklivity.zilla.runtime.engine.test.internal.guard.TestGuardHandler;

public class GuardIndexTest
{
    private final GuardNumbers numbers = new GuardNumbers();
    private final GuardIndex first = new GuardIndex(numbers);
    private final GuardIndex second = new GuardIndex(numbers);

    @Test
    public void shouldResolveGuardOfAuthorization()
    {
        GuardConfig config = guard("guard0");
        GuardRegistry registry = attach(first, config);

        long authorization = GuardIndex.authorized(7L, registry.number());

        assertSame(registry, first.resolve(authorization));
    }

    @Test
    public void shouldResolveEachOfManyGuards()
    {
        GuardRegistry guard0 = attach(first, guard("guard0"));
        GuardRegistry guard1 = attach(first, guard("guard1"));

        assertSame(guard0, first.resolve(GuardIndex.authorized(1L, guard0.number())));
        assertSame(guard1, first.resolve(GuardIndex.authorized(1L, guard1.number())));
    }

    @Test
    public void shouldResolveAuthorizationIssuedByAnotherWorker()
    {
        GuardConfig config = guard("guard0");
        GuardRegistry issuing = attach(first, config);
        GuardRegistry resolving = attach(second, config);

        long authorization = GuardIndex.authorized(0x0100_0000_0000_0007L, issuing.number());

        assertSame(resolving, second.resolve(authorization));
        assertNotSame(issuing, second.resolve(authorization));
    }

    @Test
    public void shouldNotResolveWithoutGuard()
    {
        attach(first, guard("guard0"));

        assertNull(first.resolve(NOT_AUTHORIZED));
        assertNull(first.resolve(NEEDS_PREAUTHORIZE));
        assertNull(first.resolve(42L));
        assertNull(first.resolve(GuardIndex.authorized(42L, 0)));
    }

    @Test
    public void shouldNotResolveUnknownNumber()
    {
        attach(first, guard("guard0"));

        assertNull(first.resolve(GuardIndex.authorized(1L, GuardNumbers.MAX_NUMBER)));
    }

    @Test
    public void shouldNotResolveToAnotherGuardAfterReload()
    {
        GuardConfig removed = guard("guard0");
        GuardRegistry removedRegistry = attach(first, removed);
        long authorization = GuardIndex.authorized(1L, removedRegistry.number());

        first.detach(removed, removedRegistry);
        GuardRegistry added = attach(first, guard("guard1"));

        assertNull(first.resolve(authorization));
        assertNotNull(first.resolve(GuardIndex.authorized(1L, added.number())));
    }

    @Test
    public void shouldNotResolveToSameNamedGuardAfterReload()
    {
        GuardConfig before = guard("guard0");
        GuardRegistry beforeRegistry = attach(first, before);
        long authorization = GuardIndex.authorized(1L, beforeRegistry.number());

        first.detach(before, beforeRegistry);
        attach(first, guard("guard0"));

        assertNull(first.resolve(authorization));
    }

    private static GuardConfig guard(
        String name)
    {
        return GenericGuardConfig.builder().namespace("test").name(name).type("test").build();
    }

    private static GuardRegistry attach(
        GuardIndex index,
        GuardConfig config)
    {
        GuardRegistry registry = new GuardRegistry(config, new UnitGuardContext());
        registry.attach(index);
        return registry;
    }

    private static final class UnitGuardContext implements GuardContext
    {
        @Override
        public GuardHandler attach(
            GuardConfig guard)
        {
            return new TestGuardHandler(new TestGuardConfig(guard), Runnable::run);
        }

        @Override
        public void detach(
            GuardConfig guard)
        {
        }
    }
}
