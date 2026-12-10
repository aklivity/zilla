# filesystem-http

Read-only `java.nio.file` provider for `http` and `https` URLs, mounted with
`FileSystems.newFileSystem(uri, env)`.

## Settings

Settings are read from the `env` map passed to `FileSystems.newFileSystem`.

| Property | Meaning | Default |
| --- | --- | --- |
| `zilla.filesystem.http.poll.interval` | poll interval for watching, ISO-8601 duration | `PT30S` |
| `zilla.filesystem.http.wait.interval` | `Prefer: wait` interval for watching, ISO-8601 duration | `PT24H` |
| `zilla.filesystem.http.authorization` | `Authorization` header value sent with each request | none |
| `zilla.filesystem.http.truststore` | path of the trust store | none: the JVM default trust |
| `zilla.filesystem.http.truststore.type` | trust store type | the JDK `keystore.type` default |
| `zilla.filesystem.http.truststore.password` | trust store password | none |
| `zilla.filesystem.http.keystore` | path of the key store holding the client key and certificate chain | none: no client certificate |
| `zilla.filesystem.http.keystore.type` | key store type | the JDK `keystore.type` default |
| `zilla.filesystem.http.keystore.password` | key store and key password | none |

## Trust store and key store for https

Each filesystem can have its own trust material and client credential, instead of
changing the `javax.net.ssl.*` system properties of the whole JVM.

- When neither `truststore` nor `keystore` is set, the HTTP client is built with the JVM default `SSLContext`.
- A trust store replaces the trust used to verify the server certificate.
- A key store alone keeps the JVM default trust for the server certificate and adds the client certificate.
- Server hostname verification stays on.
- Both stores are read once, when the filesystem is created. Changes to the files are not picked up.

A location that cannot be read, or a store that cannot be loaded with the given type and password,
fails `FileSystems.newFileSystem` with an `IOException` whose message names the property
(for example `zilla.filesystem.http.truststore`, `zilla.filesystem.http.keystore.type`
or `zilla.filesystem.http.keystore.password`), so a misconfigured filesystem is detected
when it is mounted and not at the first request.
