# HTTP client

`SimpleRestJsonBuilder` builds a client for a generated service on top of a ZIO Http `Client`. The examples on this page use the `HelloWorldService` from the [Quickstart](quickstart.md).

## Building a client

Pass the generated service to `SimpleRestJsonBuilder`, give it a ZIO Http `Client`, and finish with `lift` or `make`:

```scala mdoc:silent
import example.hello._
import smithy4s.zio.http._
import zio.{Task, ZIO}
import zio.http.{Client, URL}

val helloClient: ZIO[Client, Throwable, HelloWorldService[Task]] =
  for {
    url    <- ZIO.fromEither(URL.decode("https://api.example.com"))
    client <- ZIO.service[Client]
    hello  <- SimpleRestJsonBuilder(HelloWorldService).client(client).url(url).lift
  } yield hello
```

- `url` sets the base URL. Without it the client calls `http://localhost:8080`.
- `lift` returns the client in a ZIO effect. `make` returns an `Either`. Both fail with an `UnsupportedProtocolError` when the service is not annotated with `@simpleRestJson`.

## As a layer

`clientLayer` builds the client from the ZIO Http `Client` in the environment and provides it as a layer, so the rest of the application can depend on the generated service:

```scala mdoc:compile-only
import zio.ZLayer
import zio.http.URL

val helloLayer: ZLayer[Client, Throwable, HelloWorldService[Task]] =
  ZLayer
    .fromZIO(ZIO.fromEither(URL.decode("https://api.example.com")))
    .flatMap(url => SimpleRestJsonBuilder(HelloWorldService).clientLayer(url.get))

val greeting =
  ZIO
    .serviceWithZIO[HelloWorldService[Task]](_.hello("Sam", None))
    .provide(Client.default, helloLayer)
```

When you already hold a `Client`, `SimpleRestJsonBuilder(HelloWorldService).client(client).layer` does the same without an environment. `errorAwareClientLayer` and `errorAwareLayer` are the [typed-error](#typed-errors) variants.

## Calling operations

The client's operations return `Task[A]`. Each call reads its response in full and releases the connection before it completes, so there is no `Scope` to manage:

```scala mdoc:compile-only
val greeting =
  helloClient
    .flatMap(_.hello("Sam", Some("New York City")))
    .provide(Client.default)
```

## Middleware

For logging, metrics, authentication, timeouts and retries, use the ready-made [middleware module](middleware.md). This section is about writing your own.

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

## Typed errors

`liftErrorAware` and `makeErrorAware` build a client whose calls fail with a `ClientError` instead of a `Throwable`. `Modelled` holds an error the operation declares in its Smithy model, and `Unmodelled` holds every other failure, such as a connection error or a response that cannot be decoded.

This example calls the Todo service from the examples module:

```scala mdoc:compile-only
import example.todo._
import example.todo.TodoServiceOperation.GetTodoError
import zio.Console

val program: ZIO[Client, Throwable, Unit] =
  for {
    url        <- ZIO.fromEither(URL.decode("http://localhost:8091"))
    httpClient <- ZIO.service[Client]
    todos      <- SimpleRestJsonBuilder(TodoService).client(httpClient).url(url).liftErrorAware
    _ <- todos.getTodo(Id("1")).foldZIO(
      {
        case ClientError.Modelled(GetTodoError.TodoNotFoundCase(notFound)) =>
          Console.printLine(notFound.message)
        case ClientError.Unmodelled(cause) =>
          ZIO.fail(cause) // for example, retry on a connection failure instead
      },
      todo => Console.printLine(todo.title.toString)
    )
  } yield ()
```

Run it against the error-aware server with:

```shell
sbt "examples/runMain smithy4s.zio.examples.todo.ErrorAwareClientExample"
```

The server side is covered in [HTTP server](server.md#typed-errors).
