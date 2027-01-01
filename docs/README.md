# Smithy4s-ZIO

Smithy4s-ZIO is a set of small libraries that connect [Smithy4s](https://disneystreaming.github.io/smithy4s/) to the ZIO ecosystem. You describe your API in [Smithy](https://smithy.io/), Smithy4s generates the Scala code, and these modules let you serve it, call it, and work with the generated types using ZIO libraries.

The project has not reached `1.0`, so the API can change between releases.

## Modules

| Module | Integrates with | What it gives you |
|--------|-----------------|-------------------|
| `smithy4s-zio-http` | [ZIO Http](https://zio.dev/zio-http/) | Servers and clients for the [`alloy#simpleRestJson`](https://github.com/disneystreaming/alloy) protocol |
| `smithy4s-zio-http-middleware` | [ZIO Http](https://zio.dev/zio-http/) | Ready-made [middleware](middleware.md) for servers and clients: logging, metrics, authentication, timeouts and retries, all driven by the Smithy model |
| `smithy4s-zio-http-swagger` | [Swagger UI](https://swagger.io/tools/swagger-ui/) | Routes that serve the OpenAPI documentation of your services |
| `smithy4s-zio-schema` | [ZIO Schema](https://zio.dev/zio-schema/) | Conversion from a Smithy4s `Schema` to a ZIO `Schema`, which opens up the ZIO Schema codecs (JSON, Protobuf, Avro, Thrift, MessagePack) |
| `smithy4s-zio-prelude` | [ZIO Prelude](https://zio.dev/zio-prelude/) | Derivation of `Debug`, `Equal`, `Hash` and `Ord` instances from Smithy4s schemas |

## Installation

The modules are published for Scala 3. Add the ones you need to your `build.sbt`:

```scala
libraryDependencies ++= Seq(
  "io.github.yisraelu" %% "smithy4s-zio-http"    % "@VERSION@",
  "io.github.yisraelu" %% "smithy4s-zio-http-swagger" % "@VERSION@",
  "io.github.yisraelu" %% "smithy4s-zio-http-middleware" % "@VERSION@",
  "io.github.yisraelu" %% "smithy4s-zio-schema"  % "@VERSION@",
  "io.github.yisraelu" %% "smithy4s-zio-prelude" % "@VERSION@"
)
```

The latest snapshot version is `@SNAPSHOT_VERSION@`, available from the Sonatype snapshots repository.

## Where to go next

- [Quickstart](quickstart.md) builds a service and a client from a Smithy model.
- [HTTP server](server.md) covers building routes, error handling and middleware.
- [HTTP client](client.md) covers building and configuring clients.
- [ZIO Schema](zio-schema.md) and [ZIO Prelude](zio-prelude.md) cover the two data-oriented modules.

These pages assume you already know Smithy and Smithy4s. For the core concepts, see the [Smithy4s documentation](https://disneystreaming.github.io/smithy4s/) and the [Smithy documentation](https://smithy.io/).

## Protocol compliance

The HTTP module implements the `alloy#simpleRestJson` protocol and is tested with the [Smithy HTTP protocol compliance tests](https://smithy.io/2.0/additional-specs/http-protocol-compliance-tests.html), for both the client and the server. To read more about what a protocol means in this context, see [What is a protocol](https://disneystreaming.github.io/smithy4s/docs/protocols/definition).

## Credits

The HTTP module is modelled closely on the [http4s](https://http4s.org/) integration in Smithy4s.
