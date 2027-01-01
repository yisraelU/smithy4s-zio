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
| `liftApp` | `IO[UnsupportedProtocolError, Routes[R, Response]]` | You want routes you can pass straight to `Server.serve` |
| `makeApp` | `Either[UnsupportedProtocolError, Routes[R, Response]]` | Same, without the effect |
| `lift` | `IO[UnsupportedProtocolError, Routes[R, Throwable]]` | You want to combine or transform the routes before serving |
| `make` | `Either[UnsupportedProtocolError, Routes[R, Throwable]]` | Same, without the effect |

`R` is the environment the implementation needs; it is `Any` for an implementation in `Task`. The routes returned by `lift` and `make` can still fail. `liftApp` and `makeApp` call `.sandbox` on them for you, which turns any remaining failure into an HTTP response.

```scala mdoc:compile-only
import zio.http.Server

val serve =
  SimpleRestJsonBuilder
    .routes(HelloWorldImpl)
    .liftApp
    .flatMap(routes => Server.serve(routes).provide(Server.default))
```

To build the routes and serve them in one step, finish the builder with `serve`. It needs a ZIO Http `Server` and never completes:

```scala mdoc:compile-only
import zio.http.Server

val serve =
  SimpleRestJsonBuilder
    .routes(HelloWorldImpl)
    .serve
    .provide(Server.defaultWithPort(9000))
```

## Combining services

Each endpoint becomes its own ZIO Http route, declaring the endpoint's method and path. The routes of several services, or of a service and hand-written routes, can therefore be combined with `++`:

```scala mdoc:compile-only
import zio.http.{Method, Response, Routes, handler}

val health = Routes(Method.GET / "health" -> handler(Response.ok))

val combined =
  SimpleRestJsonBuilder.routes(HelloWorldImpl).liftApp.map(_ ++ health)
```

## API documentation

Smithy4s generates an OpenAPI specification for every `@simpleRestJson` service when it generates the Scala code. The `smithy4s-zio-http-swagger` module serves those specifications with Swagger UI:

```scala
libraryDependencies += "io.github.yisraelu" %% "smithy4s-zio-http-swagger" % "@VERSION@"
```

`docs` takes the services to document and returns routes that you combine with the service routes. The documentation is then available at `/docs`:

```scala mdoc:compile-only
import smithy4s.zio.http.swagger.docs

val withDocs =
  SimpleRestJsonBuilder
    .routes(HelloWorldImpl)
    .liftApp
    .map(_ ++ docs(HelloWorldService))
```

Pass several services to list them all in one page, and use `withPath` to serve the documentation somewhere else:

```scala mdoc:compile-only
import smithy4s.zio.http.swagger.docs

val internalDocs = docs.withPath("internal/api-docs")(HelloWorldService)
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

For logging, metrics, authentication and timeouts, use the ready-made [middleware module](middleware.md). This section is about writing your own.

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

## Reading from the ZIO environment

A service implementation can require an environment. The routes built from it require the same environment, so anything ZIO Http can supply per request, such as the context of a `HandlerAspect`, reaches the implementation.

```scala mdoc:compile-only
import zio.RIO
import zio.http._

case class Caller(name: String)

object GreeterImpl extends HelloWorldService[RIO[Caller, *]] {
  def hello(name: String, town: Option[String]): RIO[Caller, Greeting] =
    ZIO.serviceWith[Caller](caller => Greeting(s"Hello $name, from ${caller.name}!"))
}

val callerFromHeader: HandlerAspect[Any, Caller] =
  HandlerAspect.interceptIncomingHandler(
    Handler.fromFunction[Request] { request =>
      (request, Caller(request.rawHeader("x-caller").getOrElse("unknown")))
    }
  )

val routes: ZIO[Any, Throwable, Routes[Any, Response]] =
  SimpleRestJsonBuilder
    .routes(GreeterImpl)
    .liftApp // Routes[Caller, Response]
    .map(_ @@ callerFromHeader)
```

`flatMapErrors`, `onError` and `middleware` on the builder can use the same environment. Middleware written for handlers without an environment is adapted with `ServerEndpointMiddleware.widen`.

## Typed errors

The errors an operation declares in its Smithy model can be carried in the ZIO error channel instead of being raised as `Throwable`. Implement the generated `ErrorAware` trait and build the routes with `errorAwareRoutes`. An operation can then only fail with the errors it declares; anything else is a defect, which the server answers with a 500.

This excerpt is from the Todo service in the examples module:

```scala
import example.todo._
import example.todo.TodoServiceOperation.GetTodoError
import zio.{IO, UIO}

class ErrorAwareToDoImpl(database: Database[Todo], host: String)
    extends TodoService.ErrorAware[IO] {

  // GetTodo declares TodoNotFound, so that is all it can fail with
  def getTodo(id: Id): IO[GetTodoError, Todo] =
    database
      .get(id.value)
      .orDie // a database failure is not declared by the operation
      .someOrFail(GetTodoError.TodoNotFoundCase(TodoNotFound(s"Todo with id ${id.value} not found")))

  // ListTodos declares no errors, so it cannot fail
  def listTodos(): UIO[ListTodosOutput] =
    database.list().orDie.map(ListTodosOutput(_))

  // ...
}
```

The complete implementation is [ErrorAwareToDoImpl.scala](https://github.com/yisraelU/smithy4s-zio/blob/main/modules/examples/src/main/scala/smithy4s/zio/examples/todo/impl/ErrorAwareToDoImpl.scala). Its routes are built like any other:

```scala mdoc:compile-only
import example.todo._
import smithy4s.zio.examples.todo.impl.{ErrorAwareToDoImpl, InMemoryDatabase, PrimaryKeyGen}
import zio.http.{Response, Routes}

val routes: Task[Routes[Any, Response]] =
  for {
    db <- InMemoryDatabase.make[Todo](PrimaryKeyGen.default())
    routes <- SimpleRestJsonBuilder
      .errorAwareRoutes(new ErrorAwareToDoImpl(db, "http://localhost/todos"))
      .liftApp
  } yield routes
```

An implementation with typed errors can also read from the environment: `errorAwareRoutes` accepts `TodoService.ErrorAware[ZIO[R, *, *]]`. Run the example with:

```shell
sbt "examples/runMain smithy4s.zio.examples.todo.ErrorAwareServerExample"
```

The client side is covered in [HTTP client](client.md#typed-errors).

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
