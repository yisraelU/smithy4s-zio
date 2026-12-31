package smithy4s.zio.http

import smithy4s.example.*
import smithy4s.example.PizzaAdminServiceOperation.GetMenuError
import zio.http.{Client, Server, URL}
import zio.test.{Spec, TestAspect, TestEnvironment, ZIOSpecDefault, assertTrue}
import zio.{Schedule, Scope, Task, ZIO, ZLayer, durationInt}

object LayersSpec extends ZIOSpecDefault {

  private val impl: PizzaAdminService[Task] =
    new PizzaAdminService.Default[Task](
      ZIO.fail(new NotImplementedError("not needed"))
    ) {
      override def roundTrip(
          label: String,
          header: Option[String],
          query: Option[String],
          body: Option[String]
      ): Task[RoundTripData] =
        ZIO.succeed(RoundTripData(label, header, query, body))

      override def getMenu(restaurant: String): Task[GetMenuResult] =
        ZIO.fail(NotFoundError(restaurant))
    }

  private val served: ZLayer[Server, Nothing, URL] =
    ZLayer.scoped {
      for {
        _ <- SimpleRestJsonBuilder.routes(impl).serve.forkScoped
        port <- ZIO.serviceWithZIO[Server](_.port)
      } yield URL.decode(s"http://localhost:$port").toOption.get
    }

  private val clients =
    ZLayer.service[URL].flatMap { url =>
      val builder = SimpleRestJsonBuilder(PizzaAdminService)
      builder.clientLayer(url.get) ++ builder.errorAwareClientLayer(url.get)
    }

  private val untilServed = Schedule.recurs(50) && Schedule.spaced(100.millis)

  override def spec: Spec[TestEnvironment & Scope, Any] =
    suite("layers")(
      test("a client layer calls a service started with serve") {
        for {
          client <- ZIO.service[PizzaAdminService[Task]]
          received <- client
            .roundTrip("label", None, Some("query"), Some("body"))
            .retry(untilServed)
        } yield assertTrue(
          received == RoundTripData("label", None, Some("query"), Some("body"))
        )
      },
      test("an error-aware client layer surfaces declared errors") {
        for {
          client <- ZIO.service[PizzaAdminService.ErrorAware[ClientIO]]
          error <- client.getMenu("unknown").flip.retry(untilServed)
        } yield assertTrue(
          error == ClientError.Modelled(
            GetMenuError.NotFoundErrorCase(NotFoundError("unknown"))
          )
        )
      }
    ).provideShared(
      Server.defaultWith(_.onAnyOpenPort),
      Client.default,
      served,
      clients
    ) @@ TestAspect.withLiveClock
}
