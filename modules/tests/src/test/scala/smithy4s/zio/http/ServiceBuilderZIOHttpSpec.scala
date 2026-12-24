package smithy4s.zio.http

import smithy4s.Service
import smithy4s.kinds.PolyFunction5
import smithy4s.example.{
  PizzaAdminService,
  PizzaAdminServiceGen,
  HealthResponse,
  UnknownServerError,
  UnknownServerErrorCode
}
import smithy4s.example.guides.auth.{
  HelloWorldAuthService,
  HelloWorldAuthServiceGen,
  World,
  HealthCheckOutput
}
import smithy4s.zio.http.TestRoutes.runRoutes
import zio.http.{Request, Status}
import zio.test.Assertion.*
import zio.test.{Spec, TestEnvironment, ZIOSpecDefault, assertTrue, assertZIO}
import zio.{Scope, Task, ZIO}

object ServiceBuilderZIOHttpSpec extends ZIOSpecDefault {

  override def spec: Spec[TestEnvironment with Scope, Any] =
    suite("tests service oriented customizations")(
      test("Capable of altering the URI path of an endpoint") {
        val serviceImpl: HelloWorldAuthService[Task] =
          new HelloWorldAuthService[Task] {
            override def sayWorld(): Task[World] = ZIO.succeed(World("hello"))

            override def healthCheck(): Task[HealthCheckOutput] = ???
          }

        val builder = Service.Builder.fromService(HelloWorldAuthService)

        val mapper = new PolyFunction5[
          HelloWorldAuthServiceGen.Endpoint,
          HelloWorldAuthServiceGen.Endpoint
        ] {
          def apply[I, E, O, SI, SO](
              endpoint: HelloWorldAuthServiceGen.Endpoint[I, E, O, SI, SO]
          ): HelloWorldAuthServiceGen.Endpoint[I, E, O, SI, SO] = {
            if (endpoint.name == "SayWorld") {
              endpoint.mapSchema(
                _.withHints(
                  smithy.api.Http(
                    method = smithy.api.NonEmptyString("GET"),
                    uri = smithy.api.NonEmptyString("/yeap"),
                    code = 200
                  ),
                  smithy.api.Readonly()
                )
              )
            } else {
              endpoint
            }
          }
        }
        val modifiedService = builder
          .mapEndpointEach(mapper)
          .build

        for {
          routes <- SimpleRestJsonBuilder(modifiedService)
            .routes(serviceImpl)
            .lift
          moved <- routes.sandbox.runZIO(Request.get("/yeap"))
          original <- routes.sandbox.runZIO(Request.get("/hello"))
        } yield assertTrue(
          moved.status == Status.Ok,
          original.status == Status.NotFound
        )
      },
      test(
        "when an errorschema is removed and the service raises an error, it behaves in the same way as any other throwable"
      ) {
        val serviceImpl: PizzaAdminService[Task] =
          new PizzaAdminService.Default[Task](
            ZIO.fail(new NotImplementedError("This IO is not implemented"))
          ) {
            override def health(query: Option[String]): Task[HealthResponse] =
              ZIO.fail(
                UnknownServerError(
                  UnknownServerErrorCode.ERROR_CODE
                )
              )

          }

        val servicebuilder = Service.Builder.fromService(PizzaAdminService)
        val mapper = new PolyFunction5[
          PizzaAdminServiceGen.Endpoint,
          PizzaAdminServiceGen.Endpoint
        ] {
          def apply[I, E, O, SI, SO](
              endpoint: PizzaAdminServiceGen.Endpoint[I, E, O, SI, SO]
          ): PizzaAdminServiceGen.Endpoint[I, E, O, SI, SO] =
            endpoint.mapSchema(_.withoutError)
        }

        val modifiedService = servicebuilder
          .mapEndpointEach(mapper)
          .build

        assertZIO(
          SimpleRestJsonBuilder(modifiedService)
            .routes(serviceImpl)
            .lift
            .flatMap(routes => runRoutes(routes)(Request.get("/health")))
            .exit
        )(
          fails(
            equalTo(
              UnknownServerError(
                UnknownServerErrorCode.ERROR_CODE
              )
            )
          )
        )
      }
    )
}
