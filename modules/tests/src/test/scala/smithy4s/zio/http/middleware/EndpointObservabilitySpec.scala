package smithy4s.zio.http.middleware

import smithy4s.example.guarded.*
import zio.http.{Response, Status}
import zio.metrics.{Metric, MetricKeyType, MetricLabel, MetricState}
import zio.test.{Spec, TestEnvironment, ZIOSpecDefault, ZTestLogger, assertTrue}
import zio.{LogLevel, Scope, Task, UIO, ZIO}

object EndpointObservabilitySpec extends ZIOSpecDefault {

  private val failing = new Guarded.Impl() {
    override def whoAmI(): Task[Identity] = ZIO.fail(Denied("no"))
    override def ping(): Task[Identity] =
      ZIO.fail(new IllegalStateException("boom"))
  }

  private def entries(operation: String) =
    ZTestLogger.logOutput.map(
      _.filter(_.annotations.get("operation").contains(operation))
    )

  private val loggingSuite = suite("logging")(
    test("a served call is logged with its operation, status and duration") {
      val routes = Guarded.routes(EndpointLogging.server())
      for {
        _ <- Guarded.get(routes, "/peek")
        logged <- entries("Peek")
      } yield assertTrue(
        logged.size == 1,
        logged.head.logLevel == LogLevel.Info,
        logged.head.message().startsWith("GuardedService.Peek served in"),
        logged.head.message().endsWith(": 200"),
        logged.head.annotations.get("service")
          == Some("smithy4s.example.guarded#GuardedService"),
        logged.head.annotations.get("outcome") == Some("success"),
        logged.head.annotations.get("status") == Some("200"),
        logged.head.annotations.contains("duration_ms")
      )
    },
    test(
      "a declared error is a warning and a failure is an error with its cause"
    ) {
      val routes = Guarded.routes(EndpointLogging.server(), failing)
      for {
        _ <- Guarded.get(routes, "/whoami")
        _ <- Guarded.get(routes, "/ping")
        declared <- entries("WhoAmI")
        failed <- entries("Ping")
      } yield assertTrue(
        declared.map(_.logLevel) == zio.Chunk(LogLevel.Warning),
        declared.head.annotations.get("outcome") == Some("declared_error"),
        declared.head.message().contains("declared error Denied"),
        failed.map(_.logLevel) == zio.Chunk(LogLevel.Error),
        failed.head.annotations.get("outcome") == Some("failure"),
        failed.head.cause.failures.map(_.toString).exists(_.contains("boom"))
      )
    },
    test("the level of each outcome can be chosen") {
      val routes = Guarded.routes(EndpointLogging.server(_ => LogLevel.Debug))
      for {
        _ <- Guarded.get(routes, "/key")
        logged <- entries("WithKey")
      } yield assertTrue(logged.map(_.logLevel) == zio.Chunk(LogLevel.Debug))
    },
    test("a client call is logged with the status it received") {
      val http = Guarded.inProcess(_ =>
        ZIO.succeed(Response.status(Status.ServiceUnavailable))
      )
      val client = Guarded.client(http, EndpointLogging.client())
      for {
        _ <- client.withBasic().exit
        logged <- entries("WithBasic")
      } yield assertTrue(
        logged.size == 1,
        logged.head.logLevel == LogLevel.Error,
        logged.head.message().startsWith("GuardedService.WithBasic called in"),
        logged.head.annotations.get("outcome") == Some("error_response"),
        logged.head.annotations.get("status") == Some("503")
      )
    }
  )

  private def labels(operation: String) = Set(
    MetricLabel("service", "smithy4s.example.guarded#GuardedService"),
    MetricLabel("operation", operation)
  )

  private def requests(
      prefix: String,
      operation: String,
      outcome: String
  ): UIO[Double] =
    Metric
      .counter(s"${prefix}_requests_total")
      .tagged(labels(operation) + MetricLabel("outcome", outcome))
      .value
      .map(_.count)

  private def durations(
      prefix: String,
      operation: String
  ): UIO[MetricState.Histogram] =
    Metric
      .histogram(
        s"${prefix}_request_duration_seconds",
        MetricKeyType.Histogram.Boundaries
          .fromChunk(EndpointMetrics.defaultBoundaries)
      )
      .tagged(labels(operation))
      .value

  private def inFlight(prefix: String, operation: String): UIO[Double] =
    Metric
      .gauge(s"${prefix}_requests_in_flight")
      .tagged(labels(operation))
      .value
      .map(_.value)

  private val metricsSuite = suite("metrics")(
    test("calls are counted by outcome and timed") {
      val routes =
        Guarded.routes(EndpointMetrics.server("spec_server"), failing)
      for {
        _ <- Guarded.get(routes, "/peek")
        _ <- Guarded.get(routes, "/peek")
        _ <- Guarded.get(routes, "/whoami")
        _ <- Guarded.get(routes, "/ping")
        succeeded <- requests("spec_server", "Peek", "success")
        declared <- requests("spec_server", "WhoAmI", "declared_error")
        failed <- requests("spec_server", "Ping", "failure")
        timed <- durations("spec_server", "Peek")
        active <- inFlight("spec_server", "Peek")
      } yield assertTrue(
        succeeded == 2.0,
        declared == 1.0,
        failed == 1.0,
        timed.count == 2L,
        active == 0.0
      )
    },
    test("a call in progress is counted as in flight") {
      for {
        started <- zio.Promise.make[Nothing, Unit]
        release <- zio.Promise.make[Nothing, Unit]
        impl = new Guarded.Impl() {
          override def peek(): Task[Identity] =
            started.succeed(()) *> release.await *> Guarded.anonymous
        }
        routes = Guarded.routes(EndpointMetrics.server("spec_flight"), impl)
        fiber <- Guarded.get(routes, "/peek").fork
        _ <- started.await
        during <- inFlight("spec_flight", "Peek")
        _ <- release.succeed(())
        _ <- fiber.join
        after <- inFlight("spec_flight", "Peek")
      } yield assertTrue(during == 1.0, after == 0.0)
    },
    test("client calls are recorded under the client prefix") {
      val http = Guarded.inProcess(_ => Guarded.identity("ok"))
      val client = Guarded.client(http, EndpointMetrics.client("spec_client"))
      for {
        _ <- client.peek()
        succeeded <- requests("spec_client", "Peek", "success")
        timed <- durations("spec_client", "Peek")
      } yield assertTrue(succeeded == 1.0, timed.count == 1L)
    }
  )

  private val compositionSuite = suite("composition")(
    test("middleware compose and the later one sees the earlier one's result") {
      val routes = Guarded.routes(
        EndpointAuth
          .server[Any](_ => ZIO.unit)
          .andThen(EndpointMetrics.server("spec_composed"))
          .andThen(EndpointLogging.server())
      )
      for {
        _ <- Guarded.get(routes, "/basic")
        rejected <- requests("spec_composed", "WithBasic", "error_response")
        logged <- entries("WithBasic")
      } yield assertTrue(
        rejected == 1.0,
        logged.head.annotations.get("status") == Some("401")
      )
    }
  )

  override def spec: Spec[TestEnvironment & Scope, Any] =
    suite("endpoint observability")(
      loggingSuite,
      metricsSuite,
      compositionSuite
    ).provideSomeLayer[TestEnvironment & Scope](
      zio.Runtime.removeDefaultLoggers >>> ZTestLogger.default
    )
}
