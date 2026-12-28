# HTTP client

`SimpleRestJsonBuilder` builds a client for a generated service on top of a ZIO Http `Client`. The examples on this page use the `HelloWorldService` from the [Quickstart](quickstart.md).

## Building a client

Pass the generated service to `SimpleRestJsonBuilder`, give it a ZIO Http `Client`, and finish with `lift` or `make`:

```scala mdoc:silent
import example.hello._
import smithy4s.zio.http._
import zio.ZIO
import zio.http.{Client, URL}

val helloClient: ZIO[Client, Throwable, HelloWorldService[ResourcefulTask]] =
  for {
    url    <- ZIO.fromEither(URL.decode("https://api.example.com"))
    client <- ZIO.service[Client]
    hello  <- SimpleRestJsonBuilder(HelloWorldService).client(client).url(url).lift
  } yield hello
```

- `url` sets the base URL. Without it the client calls `http://localhost:8080`.
- `lift` returns the client in a ZIO effect. `make` returns an `Either`. Both fail with an `UnsupportedProtocolError` when the service is not annotated with `@simpleRestJson`.

## Calling operations

The client's operations return `ResourcefulTask[A]`, an alias for `ZIO[Scope, Throwable, A]`. Each call needs a `Scope`, which bounds the lifetime of the underlying HTTP request:

```scala mdoc:compile-only
import zio.Scope

val greeting =
  helloClient
    .flatMap(_.hello("Sam", Some("New York City")))
    .provide(Client.default, Scope.default)
```

To scope a single call, wrap it in `ZIO.scoped`.

## Middleware

A `ClientEndpointMiddleware` transforms the ZIO Http `Client` used for each endpoint and has access to the service and endpoint hints. For middleware that only needs the hints, extend `ClientEndpointMiddleware.Simple`. This one adds a header to every request:

```scala mdoc:silent
import smithy4s.Hints
import smithy4s.zio.http.middleware.{ClientEndpointMiddleware => Middleware}

object ClientName extends Middleware.Simple {
  def prepareWithHints(
      serviceHints: Hints,
      endpointHints: Hints
  ): Client => Client =
    _.addHeader("X-Client-Name", "my-app")
}
```

Attach it with `middleware`:

```scala mdoc:compile-only
val namedClient =
  ZIO.serviceWithZIO[Client] { client =>
    SimpleRestJsonBuilder(HelloWorldService)
      .client(client)
      .middleware(ClientName)
      .lift
  }
```
