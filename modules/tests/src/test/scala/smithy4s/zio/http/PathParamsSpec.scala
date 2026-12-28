package smithy4s.zio.http

import smithy4s.example.*
import zio.http.{Body, Request, Status, URL}
import zio.test.{Spec, TestEnvironment, ZIOSpecDefault, assertTrue}
import zio.{Scope, Task, ZIO}

object PathParamsSpec extends ZIOSpecDefault {

  // Echoes the path label in the response body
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
        ZIO.succeed(RoundTripData(label, body = Some(label)))
    }

  private def roundTrip(request: Request): Task[(Status, String)] =
    for {
      routes <- SimpleRestJsonBuilder.routes(impl).liftApp
      response <- ZIO.scoped(routes.runZIO(request))
      body <- response.body.asString
    } yield (response.status, body)

  private def post(path: String): Request =
    Request.post(URL.decode(path).toOption.get, Body.empty)

  override def spec: Spec[TestEnvironment & Scope, Any] =
    suite("path parameters")(
      test("a label is taken from the path, not from a client header") {
        val request = post("/roundTrip/real")
          .addHeader("x-smithy4s-path-params", "label=spoofed")
        roundTrip(request).map { case (status, body) =>
          assertTrue(
            status == Status.Ok,
            body == """{"label":"real","body":"real"}"""
          )
        }
      },
      test("a label containing & and = is kept whole") {
        roundTrip(post("/roundTrip/a%26b%3Dc")).map { case (status, body) =>
          assertTrue(
            status == Status.Ok,
            body == """{"label":"a&b=c","body":"a&b=c"}"""
          )
        }
      },
      test("a label containing an encoded percent sign is decoded once") {
        roundTrip(post("/roundTrip/100%2541")).map { case (status, body) =>
          assertTrue(
            status == Status.Ok,
            body == """{"label":"100%41","body":"100%41"}"""
          )
        }
      }
    )
}
