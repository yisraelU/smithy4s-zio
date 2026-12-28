# HTTP server

`SimpleRestJsonBuilder` turns an implementation of a generated service into ZIO Http routes. The examples on this page use the `HelloWorldService` from the [Quickstart](quickstart.md).

```scala mdoc:silent
import example.hello._
import smithy4s.zio.http._
import zio.{Task, ZIO}

object HelloWorldImpl extends HelloWorldService[Task] {
  def hello(name: String, town: Option[String]): Task[Greeting] =
    ZIO.succeed(Greeting(s"Hello $name!"))
}
```

## Building routes

`SimpleRestJsonBuilder.routes(impl)` returns a `RouterBuilder`. Building it checks that the service is annotated with `@simpleRestJson`, so every way of finishing the builder can report an `UnsupportedProtocolError`.

| Method | Returns | Use it when |
|--------|---------|-------------|
| `liftApp` | `IO[UnsupportedProtocolError, Routes[Any, Response]]` | You want routes you can pass straight to `Server.serve` |
| `makeApp` | `Either[UnsupportedProtocolError, Routes[Any, Response]]` | Same, without the effect |
| `lift` | `IO[UnsupportedProtocolError, HttpRoutes]` | You want to combine or transform the routes before serving |
| `make` | `Either[UnsupportedProtocolError, HttpRoutes]` | Same, without the effect |

`HttpRoutes` is an alias for `Routes[Any, Throwable]`: the routes can still fail. `liftApp` and `makeApp` call `.sandbox` on them for you, which turns any remaining failure into an HTTP response.

```scala mdoc:compile-only
import zio.http.Server

val serve =
  SimpleRestJsonBuilder
    .routes(HelloWorldImpl)
    .liftApp
    .flatMap(routes => Server.serve(routes).provide(Server.default))
```

## Combining services

Each endpoint becomes its own ZIO Http route, declaring the endpoint's method and path. The routes of several services, or of a service and hand-written routes, can therefore be combined with `++`:

```scala mdoc:compile-only
import zio.http.{Method, Response, Routes, handler}

val health = Routes(Method.GET / "health" -> handler(Response.ok))

val combined =
  SimpleRestJsonBuilder.routes(HelloWorldImpl).liftApp.map(_ ++ health)
```

## Handling errors

Errors declared in the Smithy model are part of the service contract. They are encoded by the protocol and are never changed by the error handlers below. The handlers apply to every other `Throwable`.

- `mapErrors` converts an error into another one, typically into an error that is declared in the model so that it is encoded properly.
- `flatMapErrors` does the same when the conversion needs an effect.
- `onError` runs a side effect, such as logging, and leaves the error as it is.

```scala mdoc:compile-only
val routes =
  SimpleRestJsonBuilder
    .routes(HelloWorldImpl)
    .mapErrors { case e: java.io.IOException => new IllegalStateException("Upstream unavailable", e) }
    .onError { case e => ZIO.logError(s"Request failed: ${e.getMessage}") }
    .liftApp
```

## Middleware

A `ServerEndpointMiddleware` wraps the handler of each endpoint and has access to the service and endpoint hints, so it can act on traits from the Smithy model. For middleware that only needs the hints, extend `ServerEndpointMiddleware.Simple`:

```scala mdoc:silent
import smithy4s.Hints
import smithy4s.zio.http.middleware.{ServerEndpointMiddleware => Middleware}

object ResponseLogging extends Middleware.Simple {
  def prepareWithHints(
      serviceHints: Hints,
      endpointHints: Hints
  ): ServerHandler => ServerHandler =
    _.mapZIO(response => ZIO.logInfo(s"Responded with ${response.status}").as(response))
}
```

`ServerHandler` is an alias for `Handler[Any, Throwable, Request, Response]`. Failures stay in the handler's error channel, so middleware can recover from them or let them through to the protocol's error encoding.

Attach it with `middleware`:

```scala mdoc:compile-only
val routes =
  SimpleRestJsonBuilder
    .routes(HelloWorldImpl)
    .middleware(ResponseLogging)
    .liftApp
```

The error handlers run both before and after your middleware, so they also see errors raised by the middleware itself.

By default, middleware sees an error declared in the model as a failure. Call `withEncodeErrorsBeforeMiddleware(true)` on the builder to encode those errors first, so that middleware sees them as responses.

## Configuring in one call

`routesWith` and `routesAppWith` create the builder, apply your configuration and build the routes in one step. They return an `Either`, and `routesAppWith` returns sandboxed routes:

```scala mdoc:compile-only
val routes =
  SimpleRestJsonBuilder.routesAppWith(HelloWorldImpl) { builder =>
    builder
      .middleware(ResponseLogging)
      .onError { case e => ZIO.logError(e.getMessage) }
  }
```

## Protocol options

`SimpleRestJsonBuilder` has a few options that change how payloads are encoded and decoded. Each returns a new builder that you use in the same way:

| Option | Effect |
|--------|--------|
| `withMaxArity(n)` | Sets the maximum number of elements accepted in a collection or map when decoding JSON. The default is 1024. |
| `withExplicitDefaultsEncoding(true)` | Writes fields that hold their default value into the JSON output instead of leaving them out. |
| `disableHostPrefixInjection()` | Stops clients from applying the `@endpoint(hostPrefix: ...)` trait to the request host. |

```scala mdoc:compile-only
val routes =
  SimpleRestJsonBuilder
    .withMaxArity(4096)
    .routes(HelloWorldImpl)
    .liftApp
```
