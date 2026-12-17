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
package io.aklivity.zilla.runtime.engine.test.internal.router;

import java.util.function.LongBinaryOperator;
import java.util.function.UnaryOperator;

import io.aklivity.zilla.config.engine.RouterConfig;
import io.aklivity.zilla.runtime.engine.binding.BindingHandler;
import io.aklivity.zilla.runtime.engine.router.RouteableContext;
import io.aklivity.zilla.runtime.engine.router.RouterContext;

public final class TestRouterContext implements RouterContext
{
    private final TestRouter router;
    private final BindingHandler streamFactory;

    public TestRouterContext(
        TestRouter router,
        RouteableContext context)
    {
        this.router = router;
        this.streamFactory = context.streamFactory();
    }

    @Override
    public BindingHandler streamFactory()
    {
        return streamFactory;
    }

    @Override
    public void attach(
        RouterConfig config)
    {
    }

    @Override
    public void detach(
        long routerId)
    {
    }

    @Override
    public int supplyLabelId(
        String label)
    {
        return router.supplyLabelId(label);
    }

    @Override
    public String supplyLabel(
        int labelId)
    {
        return router.supplyLabel(labelId);
    }

    @Override
    public long[] resolveAffinityIds(
        long[] local)
    {
        final UnaryOperator<long[]> resolver = TestRouter.affinityIdsResolver;
        return resolver != null ? resolver.apply(local) : local;
    }

    @Override
    public long resolveRoutedId(
        long routedId,
        long affinity)
    {
        final LongBinaryOperator resolver = TestRouter.routedResolver;
        return resolver != null ? resolver.applyAsLong(routedId, affinity) : routedId;
    }

    @Override
    public long resolveAffinityId(
        long keyHash,
        long affinity)
    {
        final LongBinaryOperator resolver = TestRouter.affinityResolver;
        return resolver != null ? resolver.applyAsLong(keyHash, affinity) : affinity;
    }
}
