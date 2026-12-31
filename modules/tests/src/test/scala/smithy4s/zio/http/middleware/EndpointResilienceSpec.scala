package smithy4s.zio.http.middleware

import smithy4s.example.guarded.*
import smithy4s.zio.http.{SimpleRestJsonBuilder, TestRoutes}
import zio.http.{Request, Response, Status, URL}
import zio.test.{Spec, TestAspect, TestEnvironment, ZIOSpecDefault, assertTrue}
import zio.{Ref, Schedule, Scope, ZIO, durationInt}

object EndpointResilienceSpec extends ZIOSpecDefault {

  private def run(
      middleware: smithy4s.zio.http.ServerEndpointMiddleware,
      path: String
  ) =
    TestRoutes.runRoutes(
      SimpleRestJsonBuilder
        .routes(new Guarded.Impl())
        .middleware(middleware)
        .make
        .toOption
        .get
    )(Request.get(URL.decode(path).toOption.get))

  private val timeoutSuite = suite("timeout")(
    test("a server operation that takes too long fails with TimedOut") {
      for {
        exit <- run(EndpointTimeout.server(50.millis), "/slow").exit
      } yield assertTrue(
        exit.causeOption.flatMap(_.failureOption).exists {
          case EndpointTimeout.TimedOut(endpoint, after) =>
            endpoint.name == "GuardedService.Slow" && after == 50.millis
          case _ => false
        }
      )
    },
    test("an operation within its limit is not affected") {
      for {
        response <- run(EndpointTimeout.server(5.seconds), "/peek")
      } yield assertTrue(response.status == Status.Ok)
    },
    test("limits can be chosen per operation") {
      val limits = EndpointTimeout.serverWith[Any] { endpoint =>
        if (endpoint.operation.name == "Slow") Some(50.millis) else None
      }
      for {
        slow <- run(limits, "/slow").exit
        other <- run(limits, "/peek")
      } yield assertTrue(slow.isFailure, other.status == Status.Ok)
    },
    test("a client call that takes too long fails with TimedOut") {
      val client = Guarded.client(
        Guarded.inProcess(_ => ZIO.never),
        EndpointTimeout.client(50.millis)
      )
      for {
        exit <- client.peek().exit
      } yield assertTrue(
        exit.causeOption.flatMap(_.failureOption).exists {
          case _: EndpointTimeout.TimedOut => true
          case _                           => false
        }
      )
    }
  )

  private def flaky(
      attempts: Ref[Int],
      failures: Int,
      failure: ZIO[Any, Throwable, Response]
  ) =
    Guarded.inProcess { _ =>
      attempts.updateAndGet(_ + 1).flatMap { attempt =>
        if (attempt <= failures) failure
        else ZIO.succeed(Response.json(s"""{"attempts":$attempt}"""))
      }
    }

  private val unavailable =
    ZIO.succeed(Response.status(Status.ServiceUnavailable))
  private val retries = EndpointRetry.client(Schedule.recurs(3))

  private val retrySuite = suite("retry")(
    test("an idempotent operation is retried on a retryable status") {
      for {
        attempts <- Ref.make(0)
        client = Guarded.client(flaky(attempts, 2, unavailable), retries)
        result <- client.putThing("id")
      } yield assertTrue(result == Attempts(3))
    },
    test("an idempotent operation is retried when the call fails") {
      for {
        attempts <- Ref.make(0)
        broken = ZIO.fail(new java.io.IOException("connection reset"))
        client = Guarded.client(flaky(attempts, 1, broken), retries)
        result <- client.putThing("id")
      } yield assertTrue(result == Attempts(2))
    },
    test(
      "an operation that is neither readonly nor idempotent is not retried"
    ) {
      for {
        attempts <- Ref.make(0)
        client = Guarded.client(flaky(attempts, 2, unavailable), retries)
        exit <- client.createThing().exit
        made <- attempts.get
      } yield assertTrue(exit.isFailure, made == 1)
    },
    test("a status outside the retryable set is not retried") {
      for {
        attempts <- Ref.make(0)
        notFound = ZIO.succeed(Response.status(Status.NotFound))
        client = Guarded.client(flaky(attempts, 2, notFound), retries)
        exit <- client.putThing("id").exit
        made <- attempts.get
      } yield assertTrue(exit.isFailure, made == 1)
    },
    test("the last response is returned once the schedule is exhausted") {
      for {
        attempts <- Ref.make(0)
        client = Guarded.client(flaky(attempts, 10, unavailable), retries)
        exit <- client.putThing("id").exit
        made <- attempts.get
      } yield assertTrue(exit.isFailure, made == 4)
    },
    test("the operations retried can be chosen") {
      for {
        attempts <- Ref.make(0)
        all = EndpointRetry.client(Schedule.recurs(3), appliesTo = _ => true)
        client = Guarded.client(flaky(attempts, 2, unavailable), all)
        result <- client.createThing()
      } yield assertTrue(result == Attempts(3))
    }
  )

  override def spec: Spec[TestEnvironment & Scope, Any] =
    suite("endpoint resilience")(timeoutSuite, retrySuite) @@
      TestAspect.withLiveClock
}
