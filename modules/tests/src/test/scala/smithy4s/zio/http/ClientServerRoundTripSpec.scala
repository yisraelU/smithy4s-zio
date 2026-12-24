package smithy4s.zio.http

import smithy4s.example.*
import zio.http.{Client, Server, URL}
import zio.test.{Spec, TestEnvironment, ZIOSpecDefault, assertTrue}
import zio.{Scope, Task, ZIO}

/**
 * Runs a generated client against a generated server over a real socket,
 * so that what is checked is what goes over the wire.
 */
object ClientServerRoundTripSpec extends ZIOSpecDefault {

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

  private val client
      : ZIO[Server & Client, Throwable, PizzaAdminService[ResourcefulTask]] =
    for {
      routes <- SimpleRestJsonBuilder.routes(impl).liftApp
      _ <- ZIO.serviceWithZIO[Server](_.install(routes))
      port <- ZIO.serviceWithZIO[Server](_.port)
      url <- ZIO.fromEither(URL.decode(s"http://localhost:$port"))
      httpClient <- ZIO.service[Client]
      client <- SimpleRestJsonBuilder(PizzaAdminService)
        .client(httpClient)
        .url(url)
        .lift
    } yield client

  override def spec: Spec[TestEnvironment & Scope, Any] =
    suite("client and server over the network")(
      test("label, header, query and body survive a round trip") {
        val sent = RoundTripData(
          label = "a b&c=d%41:é",
          header = Some("header value"),
          query = Some("q&x=y z"),
          body = Some("body")
        )
        for {
          client <- client
          received <- client.roundTrip(
            sent.label,
            sent.header,
            sent.query,
            sent.body
          )
        } yield assertTrue(received == sent)
      },
      test("a contract error reaches the client as that error") {
        for {
          client <- client
          exit <- client.getMenu("unknown").exit
        } yield assertTrue(exit == zio.Exit.fail(NotFoundError("unknown")))
      }
    ).provide(
      Server.defaultWith(_.onAnyOpenPort),
      Client.default,
      Scope.default
    )
}
