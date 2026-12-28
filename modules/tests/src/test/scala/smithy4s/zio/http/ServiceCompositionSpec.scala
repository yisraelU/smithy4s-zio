package smithy4s.zio.http

import smithy4s.example.*
import smithy4s.example.guides.auth.{
  HealthCheckOutput,
  HelloWorldAuthService,
  World
}
import zio.http.{Request, Status}
import zio.test.{Spec, TestEnvironment, ZIOSpecDefault, assertTrue}
import zio.{Scope, Task, ZIO}

object ServiceCompositionSpec extends ZIOSpecDefault {

  private val pizza: PizzaAdminService[Task] =
    new PizzaAdminService.Default[Task](
      ZIO.fail(new NotImplementedError("not needed"))
    ) {
      override def version(): Task[VersionOutput] =
        ZIO.succeed(VersionOutput("1"))
    }

  private val hello: HelloWorldAuthService[Task] =
    new HelloWorldAuthService[Task] {
      def sayWorld(): Task[World] = ZIO.succeed(World("hello"))
      def healthCheck(): Task[HealthCheckOutput] =
        ZIO.succeed(HealthCheckOutput("ok"))
    }

  override def spec: Spec[TestEnvironment & Scope, Any] =
    suite("combining services")(
      test("routes of two services combined with ++ both answer") {
        for {
          pizzaRoutes <- SimpleRestJsonBuilder.routes(pizza).liftApp
          helloRoutes <- SimpleRestJsonBuilder.routes(hello).liftApp
          combined = pizzaRoutes ++ helloRoutes
          first <- combined.runZIO(Request.get("/version"))
          second <- combined.runZIO(Request.get("/hello"))
          neither <- combined.runZIO(Request.get("/nowhere"))
        } yield assertTrue(
          first.status == Status.Ok,
          second.status == Status.Ok,
          neither.status == Status.NotFound
        )
      }
    )
}
