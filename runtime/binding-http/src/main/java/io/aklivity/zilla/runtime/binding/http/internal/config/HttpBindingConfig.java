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
package io.aklivity.zilla.runtime.binding.http.internal.config;

import static io.aklivity.zilla.config.binding.http.HttpPolicyConfig.SAME_ORIGIN;
import static java.nio.charset.StandardCharsets.UTF_8;
import static java.util.EnumSet.allOf;
import static java.util.stream.Collectors.toList;

import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.function.ToLongFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.agrona.collections.Object2ObjectHashMap;

import io.aklivity.zilla.config.binding.http.HttpAccessControlConfig;
import io.aklivity.zilla.config.binding.http.HttpAuthorizationConfig;
import io.aklivity.zilla.config.binding.http.HttpCredentialsConfig;
import io.aklivity.zilla.config.binding.http.HttpOptionsConfig;
import io.aklivity.zilla.config.binding.http.HttpParamConfig;
import io.aklivity.zilla.config.binding.http.HttpPatternConfig;
import io.aklivity.zilla.config.binding.http.HttpRequestConfig;
import io.aklivity.zilla.config.binding.http.HttpResponseConfig;
import io.aklivity.zilla.config.binding.http.HttpVersion;
import io.aklivity.zilla.config.engine.BindingConfig;
import io.aklivity.zilla.config.engine.KindConfig;
import io.aklivity.zilla.config.engine.ModelConfig;
import io.aklivity.zilla.runtime.binding.http.internal.types.HttpHeaderFW;
import io.aklivity.zilla.runtime.binding.http.internal.types.String16FW;
import io.aklivity.zilla.runtime.binding.http.internal.types.String8FW;
import io.aklivity.zilla.runtime.binding.http.internal.types.stream.HttpBeginExFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.guard.GuardHandler;
import io.aklivity.zilla.runtime.engine.limit.RouteAdmission;
import io.aklivity.zilla.runtime.engine.model.ModelHandler;

public final class HttpBindingConfig
{
    private static final Pattern BASIC_FORMAT_PATTERN =
        Pattern.compile("^\\s*Basic\\s+(?<format>[^\\\\{]*+(?:\\{[^}]++}[^\\\\{]*+)++)$");
    private static final Function<Function<String, String>, String> DEFAULT_CREDENTIALS = f -> null;
    private static final Function<String, String> DEFAULT_INJECT = credentials -> null;
    private static final SortedSet<HttpVersion> DEFAULT_VERSIONS = new TreeSet<>(allOf(HttpVersion.class));
    private static final HttpAccessControlConfig DEFAULT_ACCESS_CONTROL =
        HttpAccessControlConfig.builder().policy(SAME_ORIGIN).build();
    private static final HttpAccessControlResolver DEFAULT_ACCESS_CONTROL_RESOLVER =
        new HttpAccessControlResolver(DEFAULT_ACCESS_CONTROL);
    private static final String8FW HEADER_CONTENT_TYPE = new String8FW("content-type");
    private static final String8FW HEADER_METHOD = new String8FW(":method");
    private static final String8FW HEADER_PATH = new String8FW(":path");
    private static final String8FW HEADER_STATUS = new String8FW(":status");
    private static final HttpQueryStringComparator QUERY_STRING_COMPARATOR = new HttpQueryStringComparator();

    public final long id;
    public final String name;
    public final HttpOptionsConfig options;
    public final KindConfig kind;
    public final List<HttpRouteConfig> routes;
    private final boolean limited;
    public final ToLongFunction<String> resolveId;
    public final Function<Function<String, String>, String> credentials;
    public final GuardHandler guard;
    public final Function<String, String> inject;
    public final String8FW injectHeader;
    public final Function<String, String> injectCookie;
    public final Function<String, String> injectQuery;
    public final List<HttpRequestType> requests;
    public final Map<String8FW, String16FW> overrides;
    private final HttpAccessControlResolver accessResolver;

    public HttpBindingConfig(
        EngineContext context,
        BindingConfig binding,
        MutableDirectBufferEx modelBuffer)
    {
        this.id = binding.id;
        this.name = binding.name;
        this.kind = binding.kind;
        this.options = HttpOptionsConfig.class.cast(binding.options);
        this.overrides = new HttpOverridesResolver(options != null ? options.overrides : null).overrides;
        this.routes = binding.routes.stream().map(route ->
            new HttpRouteConfig(context, binding.id, route, overrides))
            .collect(toList());
        this.limited = routes.stream().anyMatch(r -> r.limiter() != null);
        this.accessResolver = options != null && options.access != null
            ? new HttpAccessControlResolver(options.access)
            : DEFAULT_ACCESS_CONTROL_RESOLVER;
        this.resolveId = binding.resolveId;
        final HttpAuthorizationConfig authorization = options != null ? options.authorization : null;
        this.credentials = authorization != null ? asAccessor(authorization.credentials) : DEFAULT_CREDENTIALS;
        this.guard = authorization != null ? resolveGuard(context, binding, authorization.name) : null;
        this.inject = authorization != null ? asInjector(authorization.credentials) : DEFAULT_INJECT;
        this.injectHeader = authorization != null ? asInjectHeader(authorization.credentials) : null;
        this.injectCookie = authorization != null ? asInjectCookie(authorization.credentials) : DEFAULT_INJECT;
        this.injectQuery = authorization != null ? asInjectQuery(authorization.credentials) : DEFAULT_INJECT;
        this.requests = createRequestTypes(context::supplyModel, modelBuffer);
    }

    public RouteAdmission newAdmission()
    {
        return limited ? new RouteAdmission() : null;
    }

    public HttpRouteConfig resolve(
        long traceId,
        long authorization,
        Function<String, String> headerByName,
        RouteAdmission admission)
    {
        HttpRouteConfig resolved = null;

        for (int index = 0; resolved == null && !admission.pending() && index < routes.size(); index++)
        {
            final HttpRouteConfig route = routes.get(index);
            if (route.authorized(authorization, headerByName) && route.matches(headerByName) &&
                (route.limiter() == null || admission.admit(route.id, route.limiter(), traceId, authorization)))
            {
                resolved = route;
            }
        }

        return resolved;
    }

    public HttpRouteConfig resolve(
        long authorization,
        Function<String, String> headerByName)
    {
        HttpRouteConfig resolved = null;

        for (int index = 0; resolved == null && index < routes.size(); index++)
        {
            final HttpRouteConfig route = routes.get(index);
            if (route.authorized(authorization, headerByName) && route.matches(headerByName))
            {
                resolved = route;
            }
        }

        return resolved;
    }

    public SortedSet<HttpVersion>  versions()
    {
        return options != null && options.versions != null ? options.versions : DEFAULT_VERSIONS;
    }

    public HttpAccessControlConfig access()
    {
        return options != null && options.access != null ? options.access : DEFAULT_ACCESS_CONTROL;
    }

    public HttpAccessControlResolver accessResolver()
    {
        return accessResolver;
    }

    public Function<Function<String, String>, String> credentials()
    {
        return credentials;
    }

    private GuardHandler resolveGuard(
        EngineContext context,
        BindingConfig binding,
        String guardName)
    {
        long guardId = binding.resolveId.applyAsLong(guardName);
        return context.supplyGuard(guardId);
    }

    private String8FW asInjectHeader(
        HttpCredentialsConfig credentials)
    {
        List<HttpPatternConfig> headers = credentials.headers;
        return headers != null && !headers.isEmpty() ? new String8FW(headers.get(0).name) : null;
    }

    private Function<String, String> asInjector(
        HttpCredentialsConfig credentials)
    {
        Function<String, String> injector = DEFAULT_INJECT;
        List<HttpPatternConfig> headers = credentials.headers;

        if (headers != null && !headers.isEmpty())
        {
            String pattern = headers.get(0).pattern;
            Matcher formatMatch = BASIC_FORMAT_PATTERN.matcher(pattern);

            injector = !pattern.contains("{credentials}") && formatMatch.matches()
                ? value -> value != null ? "Basic " + Base64.getEncoder().encodeToString(value.getBytes(UTF_8)) : null
                : value -> value != null ? pattern.replace("{credentials}", value) : null;
        }

        return injector;
    }

    private Function<String, String> asInjectCookie(
        HttpCredentialsConfig credentials)
    {
        Function<String, String> injector = DEFAULT_INJECT;
        List<HttpPatternConfig> cookies = credentials.cookies;

        if (cookies != null && !cookies.isEmpty())
        {
            HttpPatternConfig config = cookies.get(0);
            String prefix = config.name + "=";
            String pattern = config.pattern;
            injector = value -> value != null ? prefix + pattern.replace("{credentials}", value) : null;
        }

        return injector;
    }

    private Function<String, String> asInjectQuery(
        HttpCredentialsConfig credentials)
    {
        Function<String, String> injector = DEFAULT_INJECT;
        List<HttpPatternConfig> parameters = credentials.parameters;

        if (parameters != null && !parameters.isEmpty())
        {
            HttpPatternConfig config = parameters.get(0);
            String prefix = config.name + "=";
            String pattern = config.pattern;
            injector = value -> value != null ? prefix + pattern.replace("{credentials}", value) : null;
        }

        return injector;
    }

    private Function<Function<String, String>, String> asAccessor(
            HttpCredentialsConfig credentials)
    {
        Function<Function<String, String>, String> accessor = DEFAULT_CREDENTIALS;
        List<HttpPatternConfig> headers = credentials.headers;
        List<HttpPatternConfig> parameters = credentials.parameters;
        List<HttpPatternConfig> cookies = credentials.cookies;

        if (cookies != null && !cookies.isEmpty())
        {
            HttpPatternConfig config = cookies.get(0);
            String cookieName = config.name;

            Matcher cookieMatch =
                    Pattern.compile(String.format(
                                    "(;\\s*)?%s=%s",
                                    cookieName,
                                    config.pattern.replace("{credentials}", "(?<credentials>[^\\s]+)")))
                            .matcher("");

            accessor = orElseIfNull(accessor, hs ->
            {
                String cookie = hs.apply("cookie");
                return cookie != null && cookieMatch.reset(cookie).find()
                        ? cookieMatch.group("credentials")
                        : null;
            });
        }

        if (headers != null && !headers.isEmpty())
        {
            HttpPatternConfig config = headers.get(0);
            String headerName = config.name;
            Matcher headerMatch =
                Pattern.compile(config.pattern
                    .replace("{credentials}", "(?<credentials>[^\\s]+)")
                    .replaceFirst("Basic\\s+(:?.*\\{.+}.*)+", "Basic\\\\s+(?<base64>[A-Za-z0-9+/=]+)"))
                    .matcher("");

            Set<String> groupNames  = headerMatch.namedGroups().keySet();

            Matcher formatMatch = BASIC_FORMAT_PATTERN.matcher(config.pattern);

            Matcher userpassMatch = formatMatch.matches()
                ? Pattern.compile(formatMatch.group("format")
                    .replace("{username}", "(?<username>[^\\s]+)")
                    .replace("{password}", "(?<password>[^\\s]+)"))
                    .matcher("")
                : null;

            accessor = orElseIfNull(accessor, hs ->
            {
                String result = null;
                String header = hs.apply(headerName);
                if (header != null && headerMatch.reset(header).matches() &&
                    groupNames.contains("credentials"))
                {
                    result = headerMatch.group("credentials");
                }
                else if (header != null && headerMatch.reset(header).matches() &&
                    groupNames.contains("base64") && userpassMatch != null)
                {
                    try
                    {
                        String base64 = headerMatch.group("base64");
                        byte[] decodedBytes = Base64.getDecoder().decode(base64);
                        String decoded = new String(decodedBytes, UTF_8);

                        if (userpassMatch.reset(decoded).matches())
                        {
                            String format = formatMatch.group("format");

                            String username = userpassMatch.group("username");
                            String password = userpassMatch.group("password");

                            result = format
                                .replace("{username}", username)
                                .replace("{password}", password);
                        }
                    }
                    catch (IllegalArgumentException e)
                    {
                        // ignore
                    }
                }
                return result;
            });
        }

        if (parameters != null && !parameters.isEmpty())
        {
            HttpPatternConfig config = parameters.get(0);
            String parametersName = config.name;

            Matcher parametersMatch =
                    Pattern.compile(String.format(
                                    "(\\?|\\&)%s=%s",
                                    parametersName,
                                    config.pattern.replace("{credentials}", "(?<credentials>[^\\&]+)")))
                            .matcher("");

            accessor = orElseIfNull(accessor, hs ->
            {
                String pathWithQuery = hs.apply(":path");
                String result = null;
                if (pathWithQuery != null && parametersMatch.reset(pathWithQuery).find())
                {
                    result = parametersMatch.group("credentials");
                }
                return result;
            });
        }

        return accessor;
    }

    private List<HttpRequestType> createRequestTypes(
        Function<ModelConfig, ModelHandler> supplyModel,
        MutableDirectBufferEx modelBuffer)
    {
        List<HttpRequestType> requestTypes = new LinkedList<>();
        if (this.options != null && this.options.requests != null)
        {
            for (HttpRequestConfig request : this.options.requests)
            {
                Map<String8FW, HttpModel> headers = new HashMap<>();
                if (request.headers != null)
                {
                    for (HttpParamConfig header : request.headers)
                    {
                        headers.put(new String8FW(header.name),
                            HttpModel.decoder(supplyModel.apply(header.model), modelBuffer));
                    }
                }

                Map<String, HttpModel> pathParams = new Object2ObjectHashMap<>();
                if (request.pathParams != null)
                {
                    for (HttpParamConfig pathParam : request.pathParams)
                    {
                        pathParams.put(pathParam.name,
                            HttpModel.decoder(supplyModel.apply(pathParam.model), modelBuffer));
                    }
                }

                Map<String, HttpModel> queryParams = new TreeMap<>(QUERY_STRING_COMPARATOR);
                if (request.queryParams != null)
                {
                    for (HttpParamConfig queryParam : request.queryParams)
                    {
                        queryParams.put(queryParam.name,
                            HttpModel.decoder(supplyModel.apply(queryParam.model), modelBuffer));
                    }
                }

                List<HttpRequestType.Response> responses = new LinkedList<>();
                if (request.responses != null)
                {
                    for (HttpResponseConfig response0 : request.responses)
                    {
                        Map<String8FW, HttpModel> responseHeaders = new HashMap<>();
                        if (response0.headers != null)
                        {
                            for (HttpParamConfig header : response0.headers)
                            {
                                String8FW name = new String8FW(header.name);
                                ModelHandler model = supplyModel.apply(header.model);
                                if (model != null)
                                {
                                    responseHeaders.put(name, HttpModel.decoder(model, modelBuffer));
                                }
                            }
                        }
                        ModelHandler responseContent = response0.content != null
                            ? supplyModel.apply(response0.content)
                            : null;
                        HttpRequestType.Response response = new HttpRequestType.Response(response0.status, response0.contentType,
                            responseHeaders, responseContent);
                        responses.add(response);
                    }
                }
                ModelHandler content = request.content != null
                    ? supplyModel.apply(request.content)
                    : null;
                HttpRequestType requestType = HttpRequestType.builder()
                    .path(request.path)
                    .method(request.method)
                    .contentType(request.contentType)
                    .headers(headers)
                    .pathParams(pathParams)
                    .queryParams(queryParams)
                    .content(content)
                    .responses(responses)
                    .build();
                requestTypes.add(requestType);
            }
        }
        return requestTypes;
    }

    public HttpRequestType resolveRequestType(
        HttpBeginExFW beginEx)
    {
        HttpRequestType result = null;
        if (requests != null && !requests.isEmpty())
        {
            String path = resolveHeaderValue(beginEx, HEADER_PATH);
            String method = resolveHeaderValue(beginEx, HEADER_METHOD);
            String contentType = resolveHeaderValue(beginEx, HEADER_CONTENT_TYPE);
            for (HttpRequestType requestType : requests)
            {
                if (matchRequestMethod(requestType, method) &&
                    matchRequestContentType(requestType, contentType) &&
                    matchRequestPath(requestType, path))
                {
                    result = requestType;
                    break;
                }
            }
        }
        return result;
    }

    public HttpRequestType.Response resolveResponse(
        HttpRequestType requestType,
        HttpBeginExFW beginEx)
    {
        HttpRequestType.Response result = null;
        if (requestType != null && requestType.responses != null)
        {
            String status = resolveHeaderValue(beginEx, HEADER_STATUS);
            String contentType = resolveHeaderValue(beginEx, HEADER_CONTENT_TYPE);
            for (HttpRequestType.Response response : requestType.responses)
            {
                if (matchResponseStatus(response, status) &&
                    matchResponseContentType(response, contentType))
                {
                    result = response;
                }
            }
        }
        return result;
    }

    private boolean matchRequestMethod(
        HttpRequestType requestType,
        String method)
    {
        return method == null || requestType.method == null || method.equals(requestType.method.name());
    }

    private boolean matchRequestContentType(
        HttpRequestType requestType,
        String contentType)
    {
        return contentType == null || requestType.contentType == null || requestType.contentType.contains(contentType);
    }

    private boolean matchRequestPath(
        HttpRequestType requestType,
        String path)
    {
        return requestType.pathMatcher.reset(path).matches();
    }

    private boolean matchResponseStatus(
        HttpRequestType.Response response,
        String status)
    {
        return status == null || response.status == null || response.status.contains(status);
    }

    private boolean matchResponseContentType(
        HttpRequestType.Response response,
        String contentType)
    {
        return contentType == null || response.contentType == null || response.contentType.contains(contentType);
    }

    private static Function<Function<String, String>, String> orElseIfNull(
            Function<Function<String, String>, String> first,
            Function<Function<String, String>, String> second)
    {
        return hs ->
        {
            String result = first.apply(hs);
            return result != null ? result : second.apply(hs);
        };
    }

    private static String resolveHeaderValue(
        HttpBeginExFW beginEx,
        String8FW headerName)
    {
        String result = null;
        HttpHeaderFW header = beginEx.headers().matchFirst(h -> headerName.equals(h.name()));
        if (header != null)
        {
            result = header.value().asString();
        }
        return result;
    }
}
