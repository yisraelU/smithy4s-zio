package smithy4s.zio.http.middleware

import example.orders.*
import smithy4s.zio.http.{ServerEndpointMiddleware, SimpleRestJsonBuilder}
import zio.http.{Body, Request, Response, Status, URL}
import zio.test.{
  Spec,
  TestAspect,
  TestEnvironment,
  ZIOSpecDefault,
  ZTestLogger,
  assertTrue
}
import zio.{Ref, Schedule, Scope, Task, ZIO, durationInt}

object EndpointCombinedSpec extends ZIOSpecDefault {

  private val slowOrders = new OrderService[Task] {
    def getOrder(id: String): Task[Order] = ZIO.never
    def placeOrder(item: String, quantity: Int): Task[Order] =
      ZIO.succeed(Order("1", item, quantity, "sam"))
    def cancelOrder(id: String): Task[Unit] = ZIO.unit
    def health(): Task[HealthOutput] = ZIO.succeed(HealthOutput("ok"))
  }

  private val inferred: ServerEndpointMiddleware =
    EndpointLogging.server().andThen(EndpointMetrics.server("spec_inferred"))

  override def spec: Spec[TestEnvironment & Scope, Any] =
    suite("endpoint middleware combined")(
      test(
        "a timeout mapped on the builder is answered with the declared error"
      ) {
        val routes = SimpleRestJsonBuilder
          .routes(slowOrders)
          .middleware(EndpointTimeout.server(50.millis))
          .mapErrors { case timeout: EndpointTimeout.TimedOut =>
            Overloaded(timeout.getMessage)
          }
          .makeApp
          .toOption
          .get
        for {
          response <- routes.runZIO(
            Request.get(URL.decode("/orders/1").toOption.get)
          )
          body <- response.body.asString
        } yield assertTrue(
          response.status == Status.ServiceUnavailable,
          body.contains("OrderService.GetOrder did not complete within 50 ms")
        )
      },
      test("a request that cannot be decoded is logged as an invalid request") {
        val routes = SimpleRestJsonBuilder
          .routes(slowOrders)
          .middleware(inferred)
          .makeApp
          .toOption
          .get
        for {
          response <- routes.runZIO(
            Request.post(
              URL.decode("/orders").toOption.get,
              Body.fromString("""{"item":"tea"}""")
            )
          )
          logged <- ZTestLogger.logOutput.map(
            _.filter(_.annotations.get("operation").contains("PlaceOrder"))
          )
        } yield assertTrue(
          response.status == Status.BadRequest,
          logged.size == 1,
          logged.head.annotations.get("outcome") == Some("invalid_request"),
          logged.head.message().contains("invalid request")
        )
      },
      test("credentials are read again for every retried attempt") {
        for {
          tokens <- Ref.make(0)
          seen <- Ref.make(List.empty[Option[String]])
          http = Guarded.inProcess { request =>
            seen.update(_ :+ request.rawHeader("Authorization")) *>
              seen.get.map { all =>
                if (all.size < 3) Response.status(Status.ServiceUnavailable)
                else
                  Response.json(
                    """{"id":"1","item":"tea","quantity":1,"placedBy":"sam"}"""
                  )
              }
          }
          client = SimpleRestJsonBuilder(OrderService)
            .client(http)
            .url(URL.decode("http://localhost").toOption.get)
            .middleware(
              EndpointAuth
                .client(
                  tokens
                    .updateAndGet(_ + 1)
                    .map(n => Credentials.Bearer(s"token-$n"))
                )
                .andThen(EndpointRetry.client(Schedule.recurs(3)))
            )
            .make
            .toOption
            .get
          order <- client.getOrder("1")
          sent <- seen.get
        } yield assertTrue(
          order.id == "1",
          sent == List(
            Some("Bearer token-1"),
            Some("Bearer token-2"),
            Some("Bearer token-3")
          )
        )
      },
      test("a per-attempt timeout is retried") {
        for {
          attempts <- Ref.make(0)
          http = Guarded.inProcess { _ =>
            attempts.updateAndGet(_ + 1).flatMap { attempt =>
              if (attempt == 1) ZIO.never
              else ZIO.succeed(Response.json("""{"status":"ok"}"""))
            }
          }
          client = SimpleRestJsonBuilder(OrderService)
            .client(http)
            .url(URL.decode("http://localhost").toOption.get)
            .middleware(
              EndpointTimeout
                .client(50.millis)
                .andThen(EndpointRetry.client(Schedule.recurs(2)))
            )
            .make
            .toOption
            .get
          health <- client.health()
          made <- attempts.get
        } yield assertTrue(health.status == "ok", made == 2)
      }
    ).provideSomeLayer[TestEnvironment & Scope](
      zio.Runtime.removeDefaultLoggers >>> ZTestLogger.default
    ) @@ TestAspect.withLiveClock
}
