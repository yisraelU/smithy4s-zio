# Middleware

The `smithy4s-zio-http-middleware` module is a set of ready-made middleware for the servers and clients you build with `SimpleRestJsonBuilder`: logging, metrics, authentication, timeouts and retries.

All of it is **endpoint-aware**. Plain ZIO Http middleware sees a method and a path. This middleware sees the Smithy operation behind the request and the traits on it, so it can name the operation in a log line, label a metric with it, authenticate only the operations that the model says need it, and retry only the operations that the model says are safe to repeat.

| Middleware | Server | Client | Reads from the Smithy model |
|---|---|---|---|
| [`EndpointLogging`](#logging) | one log line per call served | one log line per call made | service and operation names |
| [`EndpointMetrics`](#metrics) | count, duration, in flight | count, duration, in flight | service and operation names |
| [`EndpointAuth`](#authentication) | checks credentials | attaches credentials | `@httpBearerAuth`, `@httpBasicAuth`, `@httpApiKeyAuth`, `@auth`, `@optionalAuth` |
| [`EndpointTimeout`](#timeouts) | limits how long an operation runs | limits how long a call waits | operation, for per-operation limits |
| [`EndpointRetry`](#retries) | | repeats a failed call | `@readonly`, `@idempotent` |

## Installation

```scala
libraryDependencies += "io.github.yisraelu" %% "smithy4s-zio-http-middleware" % "@VERSION@"
```

Everything is in one package:

```scala mdoc:silent
import smithy4s.zio.http.middleware._
```

## The example service

The examples on this page use this service. Its traits are what the middleware acts on:

```smithy
@simpleRestJson
@httpBearerAuth                       // every operation needs a bearer token...
service OrderService {
    operations: [GetOrder, PlaceOrder, CancelOrder, Health]
    errors: [NotSignedIn, Overloaded]
}

@readonly                             // safe to retry
@http(method: "GET", uri: "/orders/{id}")
operation GetOrder { ... }

@http(method: "POST", uri: "/orders", code: 201)
operation PlaceOrder { ... }          // not safe to retry

@idempotent                           // safe to retry
@http(method: "DELETE", uri: "/orders/{id}", code: 204)
operation CancelOrder { ... }

@readonly
@auth([])                             // ...except this one
@http(method: "GET", uri: "/health")
operation Health { ... }

@error("client") @httpError(401)
structure NotSignedIn { @required message: String }

@error("server") @httpError(503)
structure Overloaded { @required message: String }
```

```scala mdoc:invisible
import example.orders._
import smithy4s.zio.http.SimpleRestJsonBuilder
import zio._
import zio.http.{Client, Server, URL}

object OrdersImpl extends OrderService[Task] {
  def getOrder(id: String): Task[Order] = ZIO.fail(OrderNotFound(id))
  def placeOrder(item: String, quantity: Int): Task[Order] =
    ZIO.succeed(Order("1", item, quantity, "sam"))
  def cancelOrder(id: String): Task[Unit] = ZIO.unit
  def health(): Task[HealthOutput] = ZIO.succeed(HealthOutput("ok"))
}

val ordersUrl = URL.decode("http://localhost:8080").toOption.get
```

## A complete server

This server authenticates, enforces a time limit, records metrics and logs every call. `OrdersImpl` is an ordinary `OrderService[Task]`.

```scala mdoc:silent
def authenticate(credentials: Credentials): Task[Unit] =
  credentials match {
    case Credentials.Bearer("sam-token") => ZIO.unit
    case _                               => ZIO.fail(NotSignedIn("The token is not valid"))
  }

val serverMiddleware =
  EndpointAuth.server[Any](authenticate)
    .andThen(EndpointTimeout.server(2.seconds))
    .andThen(EndpointMetrics.server())
    .andThen(EndpointLogging.server())

val server =
  SimpleRestJsonBuilder
    .routes(OrdersImpl)
    .middleware(serverMiddleware)
    .serve
    .provide(Server.default)
```

With that in place:

```text
$ curl -i localhost:8080/health
HTTP/1.1 200 OK

$ curl -i localhost:8080/orders/1
HTTP/1.1 401 Unauthorized
www-authenticate: Bearer

$ curl -i -H 'Authorization: Bearer wrong' localhost:8080/orders/1
HTTP/1.1 401 Unauthorized
{"message":"The token is not valid"}

$ curl -i -H 'Authorization: Bearer sam-token' localhost:8080/orders/1
HTTP/1.1 404 Not Found
{"id":"1"}
```

and the server logs:

```text
level=INFO message="OrderService.Health served in 1 ms: 200" service=example.orders#OrderService operation=Health outcome=success status=200 duration_ms=1
level=WARN message="OrderService.GetOrder served in 0 ms: 401" service=example.orders#OrderService operation=GetOrder outcome=error_response status=401 duration_ms=0
level=WARN message="OrderService.GetOrder served in 1 ms: declared error NotSignedIn" service=example.orders#OrderService operation=GetOrder outcome=declared_error duration_ms=1
level=WARN message="OrderService.GetOrder served in 2 ms: declared error OrderNotFound" service=example.orders#OrderService operation=GetOrder outcome=declared_error duration_ms=2
```

## A complete client

The matching client sends the token, retries the operations that are safe to retry, gives up after five seconds, and logs every call:

```scala mdoc:silent
val clientMiddleware =
  EndpointAuth.client(Credentials.Bearer("sam-token"))
    .andThen(EndpointRetry.client(Schedule.exponential(100.millis) && Schedule.recurs(3)))
    .andThen(EndpointTimeout.client(5.seconds))
    .andThen(EndpointLogging.client())

val orders: ZIO[Client, Throwable, OrderService[Task]] =
  ZIO.serviceWithZIO[Client] { http =>
    SimpleRestJsonBuilder(OrderService)
      .client(http)
      .url(ordersUrl)
      .middleware(clientMiddleware)
      .lift
  }
```

Both programs are in the repository as a runnable example: [`OrdersExample.scala`](https://github.com/yisraelU/smithy4s-zio/blob/main/modules/examples/src/main/scala/smithy4s/zio/examples/orders/OrdersExample.scala).

## Outcomes

Logging and metrics describe how a call ended with an `Outcome`. The `label` is the value used in log annotations and metric labels.

| Outcome | Label | Meaning | Seen by |
|---|---|---|---|
| `Success(status)` | `success` | A response with a status below 400 | server, client |
| `ErrorResponse(status)` | `error_response` | A response with a status of 400 or above | server, client |
| `DeclaredError(error)` | `declared_error` | The operation failed with an error declared in the Smithy model | server |
| `InvalidRequest(error)` | `invalid_request` | The request could not be decoded into the operation's input | server |
| `Failure(error)` | `failure` | Any other failure, including a defect or an interruption | server, client |

Two things follow from where middleware sits:

- **On a server**, a declared error reaches middleware as a failure, before the protocol turns it into a response, so it is reported as `declared_error` and not by its status. If you would rather see the encoded response, call `withEncodeErrorsBeforeMiddleware(true)` on the builder, and declared errors are then reported as `error_response`.
- **On a client**, middleware sees the raw HTTP response, before it is decoded. A declared error returned by the server is therefore an `error_response` with its status.

## Logging

`EndpointLogging.server()` and `EndpointLogging.client()` write one line per call, when it completes:

```text
OrderService.GetOrder served in 12 ms: 200
OrderService.GetOrder served in 3 ms: declared error OrderNotFound
OrderService.PlaceOrder served in 1 ms: invalid request (...)
OrderService.CancelOrder called in 40 ms: 503
OrderService.GetOrder called in 5000 ms: failed with TimedOut
```

Every line carries these log annotations, which a structured logger turns into fields:

| Annotation | Example | Present |
|---|---|---|
| `service` | `example.orders#OrderService` | always |
| `operation` | `GetOrder` | always |
| `outcome` | `success` | always |
| `duration_ms` | `12` | always |
| `status` | `200` | when the call ended with a response |

A `failure` is logged with its cause, so the stack trace is in the log.

The level depends on the outcome:

| Outcome | Level |
|---|---|
| `Success` | `Info` |
| `DeclaredError`, `InvalidRequest` | `Warning` |
| `ErrorResponse` with a 4xx status | `Warning` |
| `ErrorResponse` with a 5xx status | `Error` |
| `Failure` | `Error` |

Pass a function to choose your own levels. This one keeps successful calls out of the log unless debug logging is on:

```scala mdoc:compile-only
val quiet = EndpointLogging.server[Any] {
  case Outcome.Success(_) => LogLevel.Debug
  case other              => EndpointLogging.defaultLevel(other)
}
```

Headers, query strings and bodies are never logged, so credentials and personal data stay out of the log.

## Metrics

`EndpointMetrics.server()` and `EndpointMetrics.client()` record [ZIO metrics](https://zio.dev/reference/observability/metrics/) for every operation:

| Metric | Type | Labels | Records |
|---|---|---|---|
| `smithy4s_server_requests_total` | counter | `service`, `operation`, `outcome` | calls completed |
| `smithy4s_server_request_duration_seconds` | histogram | `service`, `operation` | how long each call took |
| `smithy4s_server_requests_in_flight` | gauge | `service`, `operation` | calls in progress |

Client metrics have the same shape with the prefix `smithy4s_client`. The `service` label is the full shape id (`example.orders#OrderService`), `operation` is the operation name, and `outcome` is one of the [outcome labels](#outcomes).

The prefix and the histogram boundaries (in seconds) can be changed:

```scala mdoc:compile-only
val metrics = EndpointMetrics.server[Any](
  prefix = "orders_api",
  boundaries = Chunk(0.01, 0.05, 0.1, 0.5, 1, 5)
)
```

The metrics are ordinary ZIO metrics, so any [ZIO Metrics Connectors](https://zio.dev/zio-metrics-connectors/) backend (Prometheus, Datadog, StatsD, New Relic) exports them without further setup. Because the labels come from the model, the set of label values is fixed and small: a path such as `/orders/8731` never becomes a label.

## Authentication

`EndpointAuth` works from the auth traits in the Smithy model. You supply one function, from credentials to an effect; the model decides which operations it is called for and where the credentials are read from.

| Trait on the service | Credentials passed to you | Read from |
|---|---|---|
| `@httpBearerAuth` | `Credentials.Bearer(token)` | `Authorization: Bearer <token>` |
| `@httpBasicAuth` | `Credentials.Basic(username, password)` | `Authorization: Basic <base64>` |
| `@httpApiKeyAuth(name: "X-Api-Key", in: "header")` | `Credentials.ApiKey(key)` | the `X-Api-Key` header |
| `@httpApiKeyAuth(name: "Authorization", in: "header", scheme: "ApiKey")` | `Credentials.ApiKey(key)` | `Authorization: ApiKey <key>` |
| `@httpApiKeyAuth(name: "api_key", in: "query")` | `Credentials.ApiKey(key)` | the `api_key` query parameter |

Which schemes apply to an operation follows the Smithy rules:

- An operation accepts every scheme declared on its service.
- `@auth([...])` on the service or the operation narrows that to the schemes listed. The operation's own `@auth` wins.
- `@auth([])` turns authentication off for an operation.
- `@optionalAuth` lets a request through without credentials, but still checks credentials that are sent.

`toString` on `Credentials` hides the secret, so credentials that end up in a log line or an error message do not leak.

### On a server

```scala mdoc:compile-only
val auth = EndpointAuth.server[Any](authenticate)
```

For each request to an operation that requires authentication:

| The request | What happens |
|---|---|
| has no credentials for an accepted scheme | `401` with a `WWW-Authenticate` header for each accepted scheme. Your function is not called. |
| has credentials and your function succeeds | The operation runs. |
| has credentials and your function fails with `EndpointAuth.InvalidCredentials` | `401` with the `WWW-Authenticate` header. |
| has credentials and your function fails with an error declared in the model | The protocol encodes that error, for example a `401` with a JSON body. |
| has credentials and your function fails with anything else | The failure propagates like any other, and is a `500` unless you map it. |

To answer missing credentials with an error from your model instead of a bare `401`, pass it as the second argument:

```scala mdoc:compile-only
val auth = EndpointAuth.server[Any](authenticate, NotSignedIn("Sign in first"))
```

### Knowing who is calling

Most services need the identity of the caller, not only a yes or no. Create a `Principal`, let your function return the identity, and read it in the implementation:

```scala mdoc:silent
final case class User(name: String)

val currentUser: EndpointAuth.Principal[User] = EndpointAuth.principal[User]

def identify(credentials: Credentials): Task[User] =
  credentials match {
    case Credentials.Bearer("sam-token") => ZIO.succeed(User("sam"))
    case _                               => ZIO.fail(NotSignedIn("The token is not valid"))
  }

val identifying = currentUser.server[Any](identify)
```

```scala mdoc:compile-only
def placeOrder(item: String, quantity: Int): Task[Order] =
  currentUser.get.flatMap {
    case Some(user) => ZIO.succeed(Order("1", item, quantity, placedBy = user.name))
    case None       => ZIO.fail(NotSignedIn("Sign in first"))
  }
```

`currentUser.get` is `None` in an operation that was not authenticated: one with `@auth([])`, or one with `@optionalAuth` that was called without credentials.

### On a client

```scala mdoc:compile-only
val auth = EndpointAuth.client(Credentials.Bearer("sam-token"))
```

The credentials are attached where the trait says, and only to operations that accept that kind of credentials. A call to `Health`, which has `@auth([])`, carries no token.

Pass an effect when the credentials change over time, such as a token that is refreshed. It is run for every call:

```scala mdoc:compile-only
def currentToken: Task[String] = ZIO.succeed("sam-token")

val auth = EndpointAuth.client(currentToken.map(Credentials.Bearer(_)))
```

## Timeouts

`EndpointTimeout.server` interrupts an operation that runs longer than the limit, and `EndpointTimeout.client` stops waiting for a response. Both fail with `EndpointTimeout.TimedOut`, which names the operation and the limit.

```scala mdoc:compile-only
val serverLimit = EndpointTimeout.server[Any](2.seconds)
val clientLimit = EndpointTimeout.client(5.seconds)
```

Limits can differ per operation. Return `None` to leave an operation without a limit:

```scala mdoc:compile-only
val limits = EndpointTimeout.serverWith[Any] { endpoint =>
  endpoint.operation.name match {
    case "Health"     => Some(200.millis)
    case "PlaceOrder" => Some(10.seconds)
    case _            => Some(2.seconds)
  }
}
```

On a server, an unmapped `TimedOut` is answered with a `500`. To answer with an error from your model, map it on the builder. The builder's error mapping also applies to errors raised by middleware:

```scala mdoc:compile-only
val routes =
  SimpleRestJsonBuilder
    .routes(OrdersImpl)
    .middleware(EndpointTimeout.server(2.seconds))
    .mapErrors { case timeout: EndpointTimeout.TimedOut => Overloaded(timeout.getMessage) }
    .liftApp
```

## Retries

`EndpointRetry.client` repeats a call according to a ZIO `Schedule`:

```scala mdoc:compile-only
val retry = EndpointRetry.client(
  Schedule.exponential(100.millis).jittered && Schedule.recurs(3)
)
```

Repeating a request is only safe when the operation can be applied twice without doing something twice, and the Smithy model already says which operations those are:

| Operation | Retried |
|---|---|
| `@readonly` (`GetOrder`, `Health`) | yes |
| `@idempotent` (`CancelOrder`) | yes |
| neither (`PlaceOrder`) | no, the call is made once |

A call is retried when:

- it fails without a response, for example because the connection was refused or reset, or
- the response has one of the statuses `429`, `502`, `503` or `504`.

When the schedule is exhausted, the last response or failure is returned as it is, so the caller sees the real error and not a retry-specific one.

Both rules can be changed. This retries on `500` as well, and retries every operation of a service whose operations are all safe to repeat:

```scala mdoc:compile-only
import zio.http.Status

val retry = EndpointRetry.client(
  schedule = Schedule.recurs(2),
  retryableStatuses = EndpointRetry.defaultRetryableStatuses + Status.InternalServerError,
  appliesTo = _ => true
)
```

## Composing and ordering

`first.andThen(second)` wraps `second` around `first`. The middleware you list **last is outermost**: on a server it is the first to see the request and the last to see the response.

```text
serverMiddleware =
  EndpointAuth.server(authenticate)
    .andThen(EndpointTimeout.server(2.seconds))
    .andThen(EndpointMetrics.server())
    .andThen(EndpointLogging.server())

request ──▶ Logging ──▶ Metrics ──▶ Timeout ──▶ Auth ──▶ your service
response ◀── Logging ◀── Metrics ◀── Timeout ◀── Auth ◀──
```

The order changes what each one observes, so it is worth choosing deliberately:

| Choice | Effect |
|---|---|
| Logging and metrics outermost | They record every call, including the ones rejected by authentication and the ones that timed out. |
| Timeout outside auth | The limit covers the time spent checking credentials. |
| Client: `retry.andThen(timeout)` | The timeout is outside, so it is a budget for the whole call including all retries. |
| Client: `timeout.andThen(retry)` | The timeout is inside, so it limits each attempt, and an attempt that times out is retried. |
| Client: auth innermost | Credentials are read again for every attempt, so a retry after a token refresh uses the new token. |

`middleware` on the builders replaces what was set before, so combine everything with `andThen` and call it once.

## With a ZIO environment

Every server middleware takes the environment of your routes as a type parameter. When the middleware is passed straight to `middleware(...)`, it is inferred. When you start an `andThen` chain, state it on the first one, as the examples above do with `[Any]`.

A function passed to `EndpointAuth` can use services from the environment, and the routes then require them:

```scala mdoc:compile-only
trait Tokens {
  def verify(token: String): Task[Unit]
}

val auth = EndpointAuth.server[Tokens] {
  case Credentials.Bearer(token) => ZIO.serviceWithZIO[Tokens](_.verify(token))
  case _                         => ZIO.fail(EndpointAuth.InvalidCredentials("A bearer token is required"))
}
```

See [Reading from the ZIO environment](server.md#reading-from-the-zio-environment) for how to build routes that need an environment.

## Troubleshooting

**Every request gets a `401` and my function is never called.**
The request has no credentials in the place the trait names. Check the header or query parameter name against the trait, and that an `Authorization` header starts with the right scheme (`Bearer`, `Basic`, or the `scheme` of `@httpApiKeyAuth`).

**An operation is not authenticated at all.**
The service has no auth trait, or the operation has `@auth([])`. A scheme listed in `@auth` must also be declared on the service.

**A call is not retried.**
The operation is neither `@readonly` nor `@idempotent`, or the response status is not in the retryable set. Add the trait to the model if the operation really is safe to repeat; that also documents it for every other client.

**A declared error is logged as `declared_error` without a status.**
That is how a server sees it by default. See [Outcomes](#outcomes).

**The compiler reports a type mismatch on an `andThen` chain.**
State the environment on the first middleware of the chain: `EndpointAuth.server[Any](...)`.
